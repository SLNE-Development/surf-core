package dev.slne.surf.core.velocity.maintenance.redis.listener.event

import com.velocitypowered.api.proxy.Player
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.maintenance.MaintenanceMessages
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceKickRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceMessageRedisEvent
import dev.slne.surf.core.velocity.maintenance.redis.event.MaintenanceServerKickRedisEvent
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.redis.event.OnRedisEvent

/** Applies the maintenance events of every proxy to the players of this one, each in their language. */
object MaintenanceRedisListener {
    @OnRedisEvent
    fun onMaintenanceKick(event: MaintenanceKickRedisEvent) {
        plugin.proxy.allPlayers
            .filterNot { it.hasPermission(CorePermissions.Maintenance.BYPASS) }
            .forEach { it.disconnect(MaintenanceMessages.disconnect(it.language(), null, justStarted = true)) }
    }

    @OnRedisEvent
    fun onMaintenanceServerKick(event: MaintenanceServerKickRedisEvent) {
        val serverName = event.serverName
        plugin.proxy.allPlayers
            .filter { player -> player.currentServer.map { it.serverInfo.name == serverName }.orElse(false) }
            .filterNot { it.hasPermission(CorePermissions.Maintenance.BYPASS) }
            .forEach { it.disconnect(MaintenanceMessages.disconnect(it.language(), serverName)) }
    }

    @OnRedisEvent
    fun onMaintenanceMessage(event: MaintenanceMessageRedisEvent) {
        val key = when (event.type) {
            MaintenanceMessageRedisEvent.Type.COUNTDOWN -> "maintenance.broadcast.countdown"
            MaintenanceMessageRedisEvent.Type.CANCELLED -> "maintenance.broadcast.cancelled"
        }.let { MaintenanceMessages.scoped(it, event.server) }

        plugin.proxy.allPlayers.forEach { player ->
            val language = player.language()
            player.sendMessage(
                SurfTranslations.translate(
                    language,
                    key,
                    "server" to event.server,
                    "time" to MaintenanceMessages.formatTime(language, event.seconds),
                )
            )
        }
    }

    private fun Player.language() = SurfTranslations.language(uniqueId)
}
