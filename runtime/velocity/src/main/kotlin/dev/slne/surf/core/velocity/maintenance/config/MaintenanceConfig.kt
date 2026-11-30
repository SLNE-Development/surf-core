package dev.slne.surf.core.velocity.maintenance.config

import dev.slne.surf.api.core.config.SpongeYmlConfigClass
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import dev.slne.surf.core.velocity.maintenance.MaintenanceVelocityFeature
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

/**
 * The maintenance **state** as last seen by this proxy (`maintenance/config.yml`). The live state
 * is in Redis (`maintenance:global`, `maintenance:servers`); this file only seeds Redis when it is
 * empty, e.g. after a flush.
 */
@ConfigSerializable
data class MaintenanceConfig(
    var enabled: Boolean = false,
    var serversInMaintenance: MutableSet<String> = mutableSetOf(),
) {
    companion object : SpongeYmlConfigClass<MaintenanceConfig>(
        MaintenanceConfig::class.java,
        MaintenanceVelocityFeature.dataDirectory,
        "config.yml"
    )
}

/** What the server list shows during global maintenance, in the config store (feature `maintenance`). */
@ConfigSerializable
data class MaintenanceTexts(
    @param:Comment("MiniMessage MOTD shown in the server list during global maintenance.")
    val maintenanceMotd: String = "<#6fa8dc> CASTCRAFTER.DE </#6fa8dc><gray>- </gray><red><b>WARTUNGSARBEITEN</b></red><gray> - </gray><white>[</white><light_purple>26.3</light_purple><white>]\n" +
        "</white><#5ACFF5>     Weitere Informationen findest du im Discord.",
    @param:Comment("MiniMessage text shown instead of the version during global maintenance.")
    val versionMessage: String = "wartungsarbeiten".toSmallCaps(),
)

object MaintenanceTextsFile {
    lateinit var stored: StoredConfig<MaintenanceTexts>
        private set

    /**
     * Not migrated from `maintenance/config.yml`: that file keeps the state, and migrating it would
     * rename it. Edited texts are set again with `/surfcorevelocity config set maintenance …`.
     */
    suspend fun init() {
        stored = ConfigStore.register("maintenance")
    }
}

val maintenanceTexts: MaintenanceTexts get() = MaintenanceTextsFile.stored.value
