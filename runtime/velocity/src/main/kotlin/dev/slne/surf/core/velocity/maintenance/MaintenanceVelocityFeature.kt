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
 * ([MaintenanceRequirement]); the commands are `/surfcorevelocity maintenance …`.
 *
 * The state lives in Redis on surf-core's shared connection ([MaintenanceService]). The proxy keeps
 * a copy in `maintenance/config.yml` ([MaintenanceConfig]), written on shutdown, which seeds Redis
 * when it lost the state (no persistence, flush), so a network in maintenance does not open by
 * accident.
 */
object MaintenanceVelocityFeature : VelocityFeature {
    override val id = "maintenance"

    override suspend fun onLoad() {
        MaintenanceTextsFile.init()
        MaintenanceService.register(globalDefault = MaintenanceConfig.getConfig().enabled)
    }

    override suspend fun onEnable() {
        plugin.eventManager.register(plugin, ProxyPingListener)

        MaintenanceService.seedServers(MaintenanceConfig.getConfig().serversInMaintenance)
        JoinRequirements.register(MaintenanceRequirement.ID, MaintenanceRequirement)
    }

    override suspend fun onDisable() {
        JoinRequirements.unregister(MaintenanceRequirement.ID)
        MaintenanceService.shutdown()
        saveToConfig()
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
