package dev.slne.surf.core.velocity.maintenance

import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.maintenance.command.maintenanceCommand
import dev.slne.surf.core.velocity.maintenance.config.MaintenanceConfig
import dev.slne.surf.core.velocity.maintenance.listener.ProxyConnectionsListener
import dev.slne.surf.core.velocity.maintenance.listener.ProxyPingListener
import dev.slne.surf.core.velocity.maintenance.listener.ServerConnectionListener
import dev.slne.surf.core.velocity.plugin

/**
 * The former surf-maintenance Velocity plugin: global and per-server maintenance with countdowns,
 * MOTD and version text. Its state lives in Redis on its own connection, as before; the config
 * is `maintenance/config.yml`.
 */
object MaintenanceVelocityFeature : VelocityFeature {
    override val id = "maintenance"
    override val switchable = true

    override suspend fun onEnable() {
        maintenanceCommand()

        plugin.eventManager.register(plugin, ProxyPingListener)
        plugin.eventManager.register(plugin, ProxyConnectionsListener)
        plugin.eventManager.register(plugin, ServerConnectionListener)

        val config = MaintenanceConfig.getConfig()
        redisLoader.connect(config.enabled)

        if (redisLoader.serverMaintenanceSet.size() == 0 && config.serversInMaintenance.isNotEmpty()) {
            config.serversInMaintenance.forEach { serverName ->
                redisLoader.serverMaintenanceSet.add(serverName)
            }
        }

        MaintenanceService.initialize(redisLoader.globalState, redisLoader.serverMaintenanceSet)
    }

    override suspend fun onDisable() {
        MaintenanceService.shutdown()
        saveToConfig()
        redisLoader.disconnect()
    }

    private fun saveToConfig() {
        MaintenanceConfig.edit {
            this.enabled = MaintenanceService.globalEnabled
            this.serversInMaintenance = MaintenanceService.snapshotServerStates().toMutableSet()
        }
    }
}

val proxy get() = plugin.proxy
