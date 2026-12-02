package dev.slne.surf.core.paper.vanish.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import java.nio.file.Path
import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The vanish config, stored in the config store as feature `vanish`. The former `config.yml` of
 * the feature is migrated once. Read on every use, so edits apply at runtime.
 */
@ConfigSerializable
data class VanishConfig(
    val spoofConnectionMessages: Boolean = true
)

private const val FEATURE = "vanish"

private lateinit var stored: StoredConfig<VanishConfig>

val vanishConfig: VanishConfig get() = stored.value

suspend fun initVanishConfig(dataPath: Path) {
    stored = ConfigStore.register(FEATURE, legacyFile = dataPath.resolve("config.yml"))
}

suspend fun reloadVanishConfig() {
    ConfigStore.reloadFeature(FEATURE)
}
