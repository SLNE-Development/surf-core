package dev.slne.surf.core.velocity.player

import com.velocitypowered.api.event.ResultedEvent
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.connection.DisconnectEvent
import com.velocitypowered.api.event.connection.LoginEvent
import com.velocitypowered.api.event.player.KickedFromServerEvent
import com.velocitypowered.api.event.player.PlayerChooseInitialServerEvent
import com.velocitypowered.api.event.player.ServerConnectedEvent
import com.velocitypowered.api.proxy.Player
import dev.slne.surf.api.core.messages.CommonComponents
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.client.player.PlayerSessionLifecycle
import dev.slne.surf.core.core.common.error.SurfErrorReporter
import dev.slne.surf.core.core.common.util.niceRed
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.player.auth.AuthenticationListener
import kotlin.coroutines.cancellation.CancellationException
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull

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
                failedToLoadDataComponent(
                    "Internal server error: Timeout while loading player data.",
                    SurfErrorReporter.reportConnectionFailure(
                        player = event.player.uniqueId,
                        name = event.player.username,
                        staffMessage = "Player timed out while logging in, most likely a internal database issue. Is rabbit or microservice down?",
                    )
                )
            )
        }
    }

    @Subscribe(priority = Short.MIN_VALUE)
    suspend fun onInitialServer(event: PlayerChooseInitialServerEvent) {
        val serverName = event.initialServer.getOrNull()
            ?.serverInfo
            ?.name
            ?: error("Player has no initial server")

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
            failedToConnectComponent(
                "Internal server error: Failed to connect to the target server.",
                SurfErrorReporter.reportConnectionFailure(
                    player = event.player.uniqueId,
                    name = event.player.username,
                    staffMessage = "Player was kicked from target server during connection to ${event.server.serverInfo.name}, no other information available.",
                )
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

        VelocityPlayerSessionRegistry.replace(
            player,
            current,
            updated,
        )
    }

    private fun disconnectMissingPlayerSession(player: Player) {
        player.disconnect(
            failedToLoadDataComponent(
                "Internal server error: Failed to receive data while connecting to the initial server.",
                SurfErrorReporter.reportConnectionFailure(
                    player = player.uniqueId,
                    name = player.username,
                    staffMessage = "Player connection session was no longer authoritative while connecting to the initial server.",
                ),
            )
        )
    }

    private suspend fun handleConnect(player: Player) {
        val playerUuid = player.uniqueId
        val textureProperty = player.gameProfile.properties.find { it.name == "textures" }

        val session = PlayerSessionLifecycle.connect(
            uuid = playerUuid,
            name = player.username,
            ipAddress = player.remoteAddress.address.hostAddress,
            textureValue = textureProperty?.value,
            textureSignature = textureProperty?.signature,
            server = player.currentServer.getOrNull()?.serverInfo?.name,
            proxy = SurfProxyServer.current().name,
            transferred = AuthenticationListener.transfers.remove(playerUuid),
        )

        VelocityPlayerSessionRegistry.register(player, session)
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

        val current = VelocityPlayerSessionRegistry[player] ?: return

        val updated = PlayerSessionLifecycle.switchServer(current, toServer)
        if (updated == null) {
            log.atWarning()
                .log(
                    "Ignoring server switch for stale player session %s (%s)",
                    player.username,
                    player.uniqueId,
                )
            return
        }

        VelocityPlayerSessionRegistry.replace(
            player,
            current,
            updated,
        )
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


    private fun failedToLoadDataComponent(message: String, errorCode: String) =
        CommonComponents.renderDisconnectMessage(
            SurfComponentBuilder(),
            "DEINE SPIELERDATEN KONNTEN NICHT GELADEN WERDEN.",
            {
                spacer("Fehlercode: ")
                niceRed(errorCode)
                appendNewline()
                error(message)
                appendNewline(3)
                spacer("Beim Laden deiner Spielerdaten ist ein interner Fehler aufgetreten.")
            },
            issue = true
        )

    private fun failedToConnectComponent(message: String, errorCode: String) =
        CommonComponents.renderDisconnectMessage(
            SurfComponentBuilder(),
            "DEINE VERBINDUNG KONNTE NICHT HERGESTELLT WERDEN.",
            {
                spacer("Fehlercode: ")
                niceRed(errorCode)
                appendNewline()
                error(message)
                appendNewline(3)
                spacer("Beim Herstellen der Verbindung ist ein interner Fehler aufgetreten.")
            },
            issue = true
        )
}
