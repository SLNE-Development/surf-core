package dev.slne.surf.core.paper.player

import dev.slne.surf.core.paper.coroutine.launchIo
import dev.slne.surf.api.core.messages.adventure.uuid
import dev.slne.surf.api.core.messages.adventure.uuidOrNull
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.connection.SurfProxyServerConnectionResult
import dev.slne.surf.core.core.client.player.PlayerSessionLifecycle
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.client.connection.ConnectionKickMessages
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.network.HubCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.util.runCatchingCancellable
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.core.core.common.transfer.PlayerProxyConnectionResultWatcher
import dev.slne.surf.core.core.common.transfer.SendPlayerToProxyRequest
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.core.isStandaloneServer
import dev.slne.surf.core.paper.plugin
import io.papermc.paper.connection.PlayerConfigurationConnection
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent
import io.papermc.paper.event.player.PlayerClientLoadedWorldEvent
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerKickEvent
import org.bukkit.event.player.PlayerQuitEvent
import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent
import org.jetbrains.annotations.Blocking
import dev.slne.surf.core.api.SurfCoreApi

/** How long a joining player's network session may take to show up (or, standalone, to be created). */
private val SESSION_TIMEOUT: Duration = 2.seconds

/**
 * Standalone servers record the join with the microservice first, which takes a round trip more
 * than waiting for a session the proxy already created.
 */
private val STANDALONE_SESSION_TIMEOUT: Duration = 5.seconds

/**
 * The core's player connection handling: verifies (or, on a standalone server, creates) the
 * network session of joining players, and dispatches join and quit to every feature
 * ([PaperFeature.onPlayerJoin], [PaperFeature.onPlayerQuit]) at [EventPriority.HIGH].
 *
 * Who may join at all is decided by the join gates
 * ([dev.slne.surf.core.paper.join.PaperJoinFeature]), including the player limit.
 */
object PlayerConnectListener : Listener {
    /** The enabled features in feature order, set by the plugin once they are known. */
    @Volatile
    var features: List<PaperFeature> = emptyList()

    @EventHandler
    fun onPlayerClientLoaded(event: PlayerClientLoadedWorldEvent) {
        val player = event.player
        val session = PlayerSessionService.find(player.uniqueId)

        if (session == null) {
            player.kick(
                ConnectionKickMessages.dataLoadFailure(
                    player.language(),
                    SurfErrorReporter.reportConnectionFailure(
                        player = player.uniqueId,
                        name = player.name,
                        staffMessage = "Player not found in redis after connecting to a server, most likely a redis issue. Is redis down?",
                    )
                ), PlayerKickEvent.Cause.UNKNOWN
            )
            return
        }

        if (!event.player.hasPermission(CorePermissions.Hub.JOIN_WHERE_AM_I)) {
            return
        }

        HubCommands.whereAmI(player, player.uniqueId, player.name)
    }

    @Suppress("UnstableApiUsage")
    @EventHandler
    fun onPlayerConnect(event: AsyncPlayerConnectionConfigureEvent) {
        val uuid = event.connection.audience.uuid()

        val ready = if (isStandaloneServer) {
            createStandaloneSession(uuid, event.connection)
        } else {
            awaitPlayerState(uuid)
        }

        if (ready) {
            return
        }

        plugin.logger.severe(
            "Failed to load player data for player with UUID ${event.connection.audience.uuidOrNull()}. " +
                    "The player will be disconnected."
        )

        event.connection.disconnect(
            ConnectionKickMessages.dataLoadFailure(
                event.connection.audience.language(),
                SurfErrorReporter.reportConnectionFailure(
                    player = uuid,
                    name = runCatching { event.connection.profile.name }.getOrNull(),
                    staffMessage = if (isStandaloneServer) {
                        "Player session could not be created on a standalone server while connecting."
                    } else {
                        "Player state could not be verified in Redis while connecting to a server."
                    },
                )
            )
        )
    }

    @EventHandler
    fun onTransferred(event: PlayerJoinEvent) {
        val uuid = event.player.uniqueId

        if (PlayerSessionService.find(uuid)?.transferred != true) {
            return
        }

        CoreInstance.redisApi.publishEvent(
            SendPlayerToProxyRequest.Response(
                uuid,
                SurfProxyServerConnectionResult(SurfProxyServerConnectionResult.Status.SUCCESS)
            )
        )

        plugin.launchIo {
            PlayerProxyConnectionResultWatcher.cleanUp(uuid)
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPlayerJoin(event: PlayerJoinEvent) {
        for (feature in features) {
            try {
                feature.onPlayerJoin(event)
            } catch (e: Exception) {
                plugin.componentLogger.error("Feature ${feature.name} failed to handle the join of ${event.player.name}", e)
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun onPlayerQuit(event: PlayerQuitEvent) {
        for (feature in features) {
            try {
                feature.onPlayerQuit(event)
            } catch (e: Exception) {
                plugin.componentLogger.error("Feature ${feature.name} failed to handle the quit of ${event.player.name}", e)
            }
        }
    }

    /**
     * Standalone only: closes the network session once the connection is gone (after the quit
     * hooks, and also for players who leave during configuration, before ever joining).
     */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onStandaloneConnectionClose(event: PlayerConnectionCloseEvent) {
        if (!isStandaloneServer) return
        val session = PlayerSessionService.find(event.playerUniqueId) ?: return

        plugin.launchIo {
            PlayerSessionLifecycle.disconnect(session)
        }
    }

    /**
     * Standalone only, on shutdown: closes the sessions of the players still online. Paper
     * disables plugins before it removes the players, so [onStandaloneConnectionClose] never runs
     * for them.
     */
    suspend fun closeStandaloneSessions() {
        if (!isStandaloneServer) return
        closeStandaloneSessions(Bukkit.getOnlinePlayers().map { it.uniqueId }, "still online at shutdown")
    }

    /**
     * Standalone only, on start: closes the sessions that name this server although nobody can be
     * connected yet (left behind by a crash).
     */
    suspend fun closeStaleStandaloneSessions() {
        if (!isStandaloneServer) return
        val server = SurfCoreApi.currentServer().name
        val stale = PlayerSessionService.sessions
            .filter { it.currentServerName == server && it.currentProxyName == null }
            .map { it.uuid }
        closeStandaloneSessions(stale, "left behind by the previous run")
    }

    private suspend fun closeStandaloneSessions(players: Collection<UUID>, why: String) {
        if (players.isEmpty()) return
        val closed = withTimeoutOrNull(STANDALONE_SESSION_TIMEOUT) {
            players.count { uuid ->
                val session = PlayerSessionService.find(uuid) ?: return@count false
                runCatchingCancellable { PlayerSessionLifecycle.disconnect(session) }.getOrElse { e ->
                    plugin.componentLogger.warn("Failed to close the session of $uuid", e)
                    false
                }
            }
        }
        plugin.componentLogger.info("Closed ${closed ?: "some (timed out)"} of ${players.size} player sessions $why")
    }

    /**
     * Standalone only: there is no proxy that created the session, so this server records the join
     * and stores the session itself.
     */
    @Suppress("UnstableApiUsage")
    @Blocking
    private fun createStandaloneSession(uuid: UUID, connection: PlayerConfigurationConnection): Boolean {
        // A reconfiguration of a player who is already playing here keeps their session.
        if (Bukkit.getPlayer(uuid) != null && PlayerSessionService.find(uuid) != null) {
            return true
        }

        val profile = connection.profile
        val name = profile.name ?: return false
        val textures = profile.properties.firstOrNull { it.name == "textures" }
        val ipAddress = connection.clientAddress?.address?.hostAddress

        return runCatching {
            runBlocking {
                withTimeout(STANDALONE_SESSION_TIMEOUT) {
                    PlayerSessionLifecycle.connect(
                        uuid = uuid,
                        name = name,
                        ipAddress = ipAddress,
                        textureValue = textures?.value,
                        textureSignature = textures?.signature,
                        server = SurfCoreApi.currentServer().name,
                        proxy = null,
                        transferred = false,
                    )
                }
            }
            true
        }.getOrElse { throwable ->
            plugin.componentLogger.warn(
                "Failed to create the player session of $uuid on this standalone server",
                throwable,
            )

            false
        }
    }

    @Blocking
    private fun awaitPlayerState(uuid: UUID): Boolean {
        return runCatching {
            runBlocking {
                withTimeout(SESSION_TIMEOUT) {
                    val remote = PlayerSessionService.findRemote(uuid)
                        ?: return@withTimeout false

                    val expectedSessionId = remote.sessionId

                    while (true) {
                        if (PlayerSessionService.find(uuid)?.sessionId == expectedSessionId) {
                            return@withTimeout true
                        }

                        delay(20.milliseconds)
                    }

                    @Suppress("KotlinUnreachableCode")
                    true
                }
            }
        }.getOrElse { throwable ->
            plugin.componentLogger.warn(
                "Failed to verify Redis player state for $uuid during configuration",
                throwable,
            )

            false
        }
    }
}
