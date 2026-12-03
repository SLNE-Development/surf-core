package dev.slne.surf.core.velocity.maintenance.redis.listener.event

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.proxy.ConnectionRequestBuilder
import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.proxy.server.RegisteredServer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.maintenance.MaintenanceMessages
import dev.slne.surf.core.velocity.maintenance.MaintenanceService
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceKickRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceMessageRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceServerKickRedisEvent
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.redis.event.OnRedisEvent
import kotlin.coroutines.cancellation.CancellationException
import kotlin.jvm.optionals.getOrNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withTimeoutOrNull

/** Applies the maintenance events of every proxy to the players of this one, each in their language. */
object MaintenanceRedisListener {
    @OnRedisEvent
    fun onMaintenanceKick(event: MaintenanceKickRedisEvent) {
        plugin.proxy.allPlayers
            .filterNot { it.hasPermission(CorePermissions.Maintenance.BYPASS) }
            .forEach { it.disconnect(MaintenanceMessages.disconnect(it.language(), null, justStarted = true)) }
    }

    /**
     * Moves the players without bypass off [MaintenanceServerKickRedisEvent.serverName] to the
     * first server of the proxy's try list that is not in maintenance; only who cannot be moved is
     * disconnected.
     */
    @OnRedisEvent
    fun onMaintenanceServerKick(event: MaintenanceServerKickRedisEvent) {
        val serverName = event.serverName
        val players = plugin.proxy.allPlayers
            .filter { player -> player.currentServer.map { it.serverInfo.name == serverName }.orElse(false) }
            .filterNot { it.hasPermission(CorePermissions.Maintenance.BYPASS) }
        if (players.isEmpty()) return

        val fallbacks = plugin.proxy.configuration.attemptConnectionOrder
            .filter { it != serverName && !MaintenanceService.isServerEnabled(it) }
            .mapNotNull { plugin.proxy.getServer(it).getOrNull() }

        for (player in players) {
            plugin.container.launch { moveOrDisconnect(player, serverName, fallbacks) }
        }
    }

    private suspend fun moveOrDisconnect(player: Player, serverName: String, fallbacks: List<RegisteredServer>) {
        for (fallback in fallbacks) {
            val moved = try {
                withTimeoutOrNull(10.seconds) {
                    player.createConnectionRequest(fallback).connect().await().status ==
                        ConnectionRequestBuilder.Status.SUCCESS
                } == true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }

            if (moved) {
                player.sendMessage(
                    SurfTranslations.translate(
                        player.language(),
                        "maintenance.broadcast.moved-server",
                        "server" to serverName,
                        "target" to fallback.serverInfo.name,
                    )
                )
                return
            }
        }

        player.disconnect(MaintenanceMessages.disconnect(player.language(), serverName))
    }

    /** Old proxies still announce countdowns this way; new ones announce locally ([announceCountdown]). */
    @OnRedisEvent
    fun onMaintenanceMessage(event: MaintenanceMessageRedisEvent) {
        when (event.type) {
            MaintenanceMessageRedisEvent.Type.COUNTDOWN -> announceCountdown(event.server, event.seconds)
            MaintenanceMessageRedisEvent.Type.CANCELLED -> broadcast("maintenance.broadcast.cancelled", event.server, 0)
        }
    }

    /** Tells the players of this proxy that maintenance of [server] (`null`: network) starts in [seconds]. */
    fun announceCountdown(server: String?, seconds: Long) =
        broadcast("maintenance.broadcast.countdown", server, seconds)

    private fun broadcast(base: String, server: String?, seconds: Long) {
        val key = MaintenanceMessages.scoped(base, server)

        plugin.proxy.allPlayers.forEach { player ->
            val language = player.language()
            player.sendMessage(
                SurfTranslations.translate(
                    language,
                    key,
                    "server" to server,
                    "time" to MaintenanceMessages.formatTime(language, seconds),
                )
            )
        }
    }

    private fun Player.language() = SurfTranslations.language(uniqueId)
}
