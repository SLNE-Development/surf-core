package dev.slne.surf.core.velocity.player

import com.velocitypowered.api.event.ResultedEvent
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.connection.DisconnectEvent
import com.velocitypowered.api.event.connection.LoginEvent
import com.velocitypowered.api.event.player.KickedFromServerEvent
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent
import com.velocitypowered.api.event.player.ServerConnectedEvent
import com.velocitypowered.api.proxy.Player
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.client.connection.ConnectionKickMessages
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.player.PlayerSessionLifecycle
import dev.slne.surf.core.core.client.player.reassert
import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.player.auth.AuthenticationListener
import kotlin.coroutines.cancellation.CancellationException
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull
import dev.slne.surf.core.api.SurfCoreApi

/**
 * Opens, updates and closes the network session of every player connecting through this proxy
 * (see [PlayerSessionLifecycle]) and dispatches [VelocityFeature.onNetworkJoin] and
 * [VelocityFeature.onNetworkQuit] to the enabled features.
 */
object ConnectionListener {
    private val log = logger()

    /** The enabled features, in registration order; set by the plugin before it enables them. */
    @Volatile
    var features: List<VelocityFeature> = emptyList()

    @Subscribe(priority = Short.MIN_VALUE)
    suspend fun onLogin(event: LoginEvent) {
        // Refused by a join gate (or another plugin): no session for a player who does not join.
        if (!event.result.isAllowed) {
            return
        }

        withTimeoutOrNull(5.seconds) {
            handleConnect(event.player)
        } ?: run {
            val session = VelocityPlayerSessionRegistry.remove(event.player)

            if (session != null) {
                withTimeoutOrNull(1.seconds) {
                    PlayerSessionLifecycle.disconnect(session)
                }
            }

            log.atWarning()
                .log(
                    "[connection timeout] %s (%s) took too long to log in",
                    event.player.username,
                    event.player.remoteAddress,
                )

            event.result = ResultedEvent.ComponentResult.denied(
                ConnectionKickMessages.dataLoadFailure(
                    event.player.language(),
                    SurfErrorReporter.reportConnectionFailure(
                        player = event.player.uniqueId,
                        name = event.player.username,
                        staffMessage = "Player timed out while logging in, most likely a internal database issue. Is rabbit or microservice down?",
                    ),
                    ConnectionKickMessages.Reason.LOGIN_TIMEOUT,
                )
            )
        }
    }

    @Subscribe(priority = Short.MIN_VALUE)
    suspend fun onInitialServer(event: PlayerChooseInitialServerEvent) {
        val serverName = event.initialServer.getOrNull()
            ?.serverInfo
            ?.name
        if (serverName == null) {
            // Every server of the try list is down: Velocity tells the player there is none.
            log.atWarning().log("No initial server for %s; none of the try list is available", event.player.username)
            return
        }

        handleInitialServer(event.player, serverName)
    }

    @Subscribe(priority = Short.MIN_VALUE)
    fun onKickedFromServer(event: KickedFromServerEvent) {
        if (!event.kickedDuringServerConnect()) {
            return
        }

        if (event.serverKickReason.isPresent) {
            return
        }

        if (event.result !is KickedFromServerEvent.DisconnectPlayer) {
            return
        }

        event.result = KickedFromServerEvent.DisconnectPlayer.create(
            ConnectionKickMessages.connectFailure(
                event.player.language(),
                SurfErrorReporter.reportConnectionFailure(
                    player = event.player.uniqueId,
                    name = event.player.username,
                    staffMessage = "Player was kicked from target server during connection to ${event.server.serverInfo.name}, no other information available.",
                ),
                ConnectionKickMessages.Reason.TARGET_SERVER,
            )
        )
    }

    @Subscribe
    suspend fun onConnected(event: ServerConnectedEvent) {
        val toServer = event.server.serverInfo.name
        val previousServer = event.previousServer.getOrNull()
            ?.serverInfo
            ?.name

        if (previousServer == null) {
            // The player arrived: announces the network join (Velocity may have fallen back to
            // another server than the one chosen as initial).
            arrive(event.player, toServer, from = null)
            dispatch("network join") { it.onNetworkJoin(event.player, toServer) }
            return
        }

        handleSwitch(
            player = event.player,
            fromServer = previousServer,
            toServer = toServer,
        )
    }

    @Subscribe
    suspend fun onDisconnect(event: DisconnectEvent) {
        handleDisconnect(
            event.player,
            event.loginStatus,
        )
    }

    /** Runs [hook] for every enabled feature in order; a failing feature does not stop the others. */
    private suspend fun dispatch(hookName: String, hook: suspend (VelocityFeature) -> Unit) {
        for (feature in features) {
            try {
                hook(feature)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.atWarning()
                    .withCause(e)
                    .log("Feature '%s' failed to handle %s", feature.id, hookName)
            }
        }
    }

    private suspend fun handleInitialServer(player: Player, serverName: String) {
        log.atInfo()
            .log(
                "[New connection] %s (%s) connected to '%s'",
                player.username,
                player.remoteAddress,
                serverName
            )

        val current = VelocityPlayerSessionRegistry[player]
        if (current == null) {
            disconnectMissingPlayerSession(player)
            return
        }

        val updated = PlayerSessionLifecycle.switchServer(current, serverName)
        if (updated == null) {
            disconnectMissingPlayerSession(player)
            return
        }

        keepTrack(player, current, updated)
    }

    /**
     * Remembers [updated], just stored for [player]. If the player disconnected meanwhile, nobody
     * would close it any more, so it is closed here, announcing the leave if the join was.
     */
    private suspend fun keepTrack(player: Player, current: PlayerSession, updated: PlayerSession) {
        VelocityPlayerSessionRegistry.replace(player, current, updated)
        if (VelocityPlayerSessionRegistry[player] == null) {
            PlayerSessionLifecycle.disconnect(updated)
        }
    }

    /**
     * Writes the [server] that [player] reached into their session and announces the join (first
     * server, [from] is `null`) or the switch. If Redis lost the session, it is stored again first,
     * but only while the player is connected: a closed session must not come back.
     *
     * @return whether the session is still the one of this connection
     */
    private suspend fun arrive(player: Player, server: String, from: String?): Boolean {
        val current = VelocityPlayerSessionRegistry[player] ?: return true

        var updated = PlayerSessionLifecycle.arrive(current, server, from)
        if (updated == null && VelocityPlayerSessionRegistry[player] != null && PlayerSessionService.reassert(current)) {
            updated = PlayerSessionLifecycle.arrive(current, server, from)
        }
        if (updated == null) return false

        keepTrack(player, current, updated)
        return true
    }

    private fun disconnectMissingPlayerSession(player: Player) {
        player.disconnect(
            ConnectionKickMessages.dataLoadFailure(
                player.language(),
                SurfErrorReporter.reportConnectionFailure(
                    player = player.uniqueId,
                    name = player.username,
                    staffMessage = "Player connection session was no longer authoritative while connecting to the initial server.",
                ),
                ConnectionKickMessages.Reason.INITIAL_SERVER,
            )
        )
    }

    private suspend fun handleConnect(player: Player) {
        val playerUuid = player.uniqueId
        val textureProperty = player.gameProfile.properties.find { it.name == "textures" }
        val transferred = AuthenticationListener.transfers.remove(playerUuid)

        DuplicateLoginGuard.guardLogin(playerUuid, transferred) {
            PlayerSessionLifecycle.connect(
                uuid = playerUuid,
                name = player.username,
                ipAddress = player.remoteAddress.address.hostAddress,
                textureValue = textureProperty?.value,
                textureSignature = textureProperty?.signature,
                server = player.currentServer.getOrNull()?.serverInfo?.name,
                proxy = SurfCoreApi.currentProxy().name,
                transferred = transferred,
                // Registered before it is stored: a login timeout while storing still finds and removes it.
                beforeStore = { session -> VelocityPlayerSessionRegistry.register(player, session) },
            )
        }
    }

    private suspend fun handleSwitch(
        player: Player,
        fromServer: String,
        toServer: String,
    ) {
        log.atInfo()
            .log(
                "[Connection update] %s was redirected from '%s' to '%s'",
                player.username,
                fromServer,
                toServer
            )

        if (!arrive(player, toServer, from = fromServer)) {
            log.atWarning()
                .log(
                    "Ignoring server switch for stale player session %s (%s)",
                    player.username,
                    player.uniqueId,
                )
        }
    }

    private suspend fun handleDisconnect(
        velocityPlayer: Player,
        loginStatus: DisconnectEvent.LoginStatus,
    ) {
        if (loginStatus == DisconnectEvent.LoginStatus.SUCCESSFUL_LOGIN) {
            log.atInfo()
                .log(
                    "[Connection closed] %s (%s) disconnected",
                    velocityPlayer.username,
                    velocityPlayer.remoteAddress
                )

            // Only players that were announced as online are announced as offline.
            dispatch("network quit") { it.onNetworkQuit(velocityPlayer) }
        } else {
            log.atInfo()
                .log(
                    "[Connection closed] %s failed to connect: %s",
                    velocityPlayer.username,
                    loginStatus.name
                )
        }

        val session = VelocityPlayerSessionRegistry.remove(velocityPlayer) ?: return

        if (!PlayerSessionLifecycle.disconnect(session)) {
            log.atInfo()
                .log(
                    "Did not invalidate stale player session %s for %s because Redis already contains a newer state",
                    session.sessionId,
                    session.uuid,
                )
        }
    }

}
