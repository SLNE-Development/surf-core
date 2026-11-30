package dev.slne.surf.core.velocity.maintenance

import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.maintenance.command.maintenanceAdminActions
import dev.slne.surf.core.velocity.maintenance.config.MaintenanceConfig
import dev.slne.surf.core.velocity.maintenance.config.MaintenanceTextsFile
import dev.slne.surf.core.velocity.maintenance.listener.ProxyPingListener
import dev.slne.surf.core.velocity.plugin

/**
 * The former surf-maintenance Velocity plugin: global and per-server maintenance with countdowns,
 * MOTD and version text. Who may join is decided by the `maintenance` join gate
 * ([MaintenanceRequirement]); the commands are `/surfcorevelocity maintenance …`. Its state lives
 * in Redis on its own connection, as before; the config is `maintenance/config.yml`.
 */
object MaintenanceVelocityFeature : VelocityFeature {
    override val id = "maintenance"
    override suspend fun onLoad() {
        MaintenanceTextsFile.init()
    }

    override suspend fun onEnable() {
        plugin.eventManager.register(plugin, ProxyPingListener)

        val config = MaintenanceConfig.getConfig()
        redisLoader.connect(config.enabled)

        if (redisLoader.serverMaintenanceSet.size() == 0 && config.serversInMaintenance.isNotEmpty()) {
            config.serversInMaintenance.forEach { serverName ->
                redisLoader.serverMaintenanceSet.add(serverName)
            }
        }

        MaintenanceService.initialize(redisLoader.globalState, redisLoader.serverMaintenanceSet)
        JoinRequirements.register(MaintenanceRequirement.ID, MaintenanceRequirement)
    }

    override suspend fun onDisable() {
        JoinRequirements.unregister(MaintenanceRequirement.ID)
        MaintenanceService.shutdown()
        saveToConfig()
        redisLoader.disconnect()
    }

    override fun adminActions() = maintenanceAdminActions()

    private fun saveToConfig() {
        MaintenanceConfig.edit {
            this.enabled = MaintenanceService.globalEnabled
            this.serversInMaintenance = MaintenanceService.snapshotServerStates().toMutableSet()
        }
    }
}

val proxy get() = plugin.proxy
