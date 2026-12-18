package dev.slne.surf.core.minestom.player

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.minestom.coroutine.minestomScope
import dev.slne.surf.api.minestom.event.EventRegistrar
import dev.slne.surf.api.minestom.extension.addListener
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.api.minestom.player.event.AsyncPlayerCountEvent
import dev.slne.surf.core.api.server.connection.SurfProxyServerConnectionResult
import dev.slne.surf.core.api.feature.SurfFeatures
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.core.client.join.BackendJoinChecks
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.network.HubCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.client.connection.ConnectionKickMessages
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.core.core.client.player.SessionAvailability
import dev.slne.surf.core.core.client.player.awaitSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.player.redis.SurfPlayerResyncRedisEvent
import dev.slne.surf.core.core.common.transfer.PlayerProxyConnectionResultWatcher
import dev.slne.surf.core.core.common.transfer.SendPlayerToProxyRequest
import dev.slne.surf.core.minestom.MinestomFeature
import java.util.*
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import net.minestom.server.entity.Player
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.event.player.PlayerDisconnectEvent
import net.minestom.server.event.player.PlayerSpawnEvent

/**
 * The core's view of players connecting to this server: verifies each player's network session
 * while they are configured (kicking them if it cannot be verified), handles their first spawn
 * (where-am-I message, proxy transfer response) and then hands the join, and later the quit, to
 * every feature (see [dispatchTo]).
 */
object MinestomPlayerConnectListener : EventRegistrar {
    private val log = logger()

    /** The features that get [MinestomFeature.onPlayerJoin] and [MinestomFeature.onPlayerQuit]. */
    @Volatile
    private var features: List<MinestomFeature> = emptyList()

    /** Hands every player join and quit to [features], in their order, after the core handled it. */
    fun dispatchTo(features: List<MinestomFeature>) {
        this.features = features
    }

    override fun register(node: EventNode<Event>) {
        node.addListener<AsyncPlayerCountEvent>(::onPlayerCountCheck)
        node.addListener<AsyncPlayerConfigurationEvent>(::onPlayerConfiguration)
        node.addListener<PlayerSpawnEvent>(::onPlayerSpawn)
        node.addListener<PlayerDisconnectEvent>(::onPlayerDisconnect)
    }

    /** The `max-players` join gate owns the player limit (see [JoinMinestomFeature]). */
    private fun onPlayerCountCheck(event: AsyncPlayerCountEvent) {
        event.allow()
    }

    private fun onPlayerConfiguration(event: AsyncPlayerConfigurationEvent) {
        if (!event.isFirstConfig) {
            return
        }

        val player = event.player
        val availability = awaitSession(player.uuid)
        if (availability == SessionAvailability.READY) {
            // Join gates, for players the proxy did not check for this server.
            if (!SurfFeatures.isEnabled(JoinRequirements.FEATURE)) return
            val denial = runBlocking { BackendJoinChecks.checkArrivalBounded(player.uuid, player.username, player.language()) }
            if (denial != null) {
                player.kick(denial.reason)
            }
            return
        }

        val errorCode = SurfErrorReporter.reportConnectionFailure(
            player = player.uuid,
            name = player.username,
            staffMessage = when (availability) {
                SessionAvailability.MISSING_IN_REDIS ->
                    "Redis has no session for the player while connecting to a Minestom server, and no proxy stored it again."

                SessionAvailability.NOT_SYNCED ->
                    "The player's session is in Redis but did not reach this Minestom server in time."

                else -> "Player state could not be verified in Redis while connecting to a Minestom server."
            },
        )

        player.kick(ConnectionKickMessages.dataLoadFailure(player.language(), errorCode))
    }

    /** Waits at most two seconds for the session of [uuid]; `null` if Redis could not be asked. */
    private fun awaitSession(uuid: UUID): SessionAvailability? = runCatching {
        runBlocking {
            PlayerSessionService.awaitSession(uuid, 2.seconds) {
                CoreInstance.redisApi.publishEvent(SurfPlayerResyncRedisEvent)
            }
        }
    }.getOrElse { throwable ->
        log.atWarning()
            .withCause(throwable)
            .log("Failed to verify Redis player state for %s during Minestom configuration", uuid)

        null
    }

    private fun onPlayerSpawn(event: PlayerSpawnEvent) {
        if (!event.isFirstSpawn) return

        val player = event.player
        val joined = try {
            handleFirstSpawn(player)
        } catch (e: Exception) {
            log.atSevere().withCause(e).log("Failed to handle the first spawn of %s", player.uuid)
            true
        }

        if (joined) forEachFeature("join") { it.onPlayerJoin(player) }
    }

    /** `false` if [player] was kicked because they have no session. */
    private fun handleFirstSpawn(player: Player): Boolean {
        val session = PlayerSessionService.find(player.uuid)
        if (session == null) {
            // As on Paper (PSE-23): without a session every SurfPlayer lookup says "offline", so
            // the player must not play here (and the features' join hooks do not run).
            player.kick(
                ConnectionKickMessages.dataLoadFailure(
                    player.language(),
                    SurfErrorReporter.reportConnectionFailure(
                        player = player.uuid,
                        name = player.username,
                        staffMessage = "Player not found in redis after spawning on a Minestom server, most likely a redis issue. Is redis down?",
                    ),
                )
            )
            return false
        }

        if (player.hasPermission(CorePermissions.Hub.JOIN_WHERE_AM_I)) {
            HubCommands.whereAmI(player, player.uuid, player.username)
        }

        if (!session.transferred) {
            return true
        }

        CoreInstance.redisApi.publishEvent(
            SendPlayerToProxyRequest.Response(
                session.uuid,
                SurfProxyServerConnectionResult(SurfProxyServerConnectionResult.Status.SUCCESS),
            )
        )
        minestomScope.launch {
            PlayerProxyConnectionResultWatcher.cleanUp(session.uuid)
        }
        return true
    }

    private fun onPlayerDisconnect(event: PlayerDisconnectEvent) {
        forEachFeature("quit") { it.onPlayerQuit(event.player) }
    }

    /**
     * Runs [action] for every feature; a failing feature does not keep the others from running.
     */
    private inline fun forEachFeature(event: String, action: (MinestomFeature) -> Unit) {
        for (feature in features) {
            try {
                action(feature)
            } catch (e: Exception) {
                log.atSevere()
                    .withCause(e)
                    .log("Feature '%s' failed to handle a player %s", feature.id, event)
            }
        }
    }
}
