package dev.slne.surf.core.core.client.feature

import dev.slne.surf.api.core.config.createSpongeYmlConfigManager
import dev.slne.surf.api.core.config.surfConfigApi
import java.nio.file.Path
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

@ConfigSerializable
data class FeatureSwitchesConfig(
    @param:Comment(
        "Switches the features that used to be separate plugins (and were only installed on some " +
            "servers) on or off for this server. A feature that is off loads nothing here."
    )
    val features: MutableMap<String, Boolean> = linkedMapOf(),
)

/**
 * `features.yml` in the root of a platform plugin's folder.
 *
 * Only the features that were separate plugins before the merge into surf-core are switchable
 * here, because those plugins were installed on some servers only (for example whitelist and
 * deathmessages). Missing entries are written with their default, existing entries are never
 * changed. The full per-server feature switch (every feature, an API that fails hard when its
 * feature is off, dependencies between features) replaces this later.
 */
object FeatureSwitches {
    /**
     * Reads `features.yml` from [dataPath], adds every feature of [defaults] that is not listed
     * yet with its default value and returns whether each feature of [defaults] is enabled.
     */
    fun load(dataPath: Path, defaults: Map<String, Boolean>): Map<String, Boolean> {
        val manager = surfConfigApi.createSpongeYmlConfigManager<FeatureSwitchesConfig>(
            dataPath,
            "features.yml",
        )
        val features = manager.config.features
        val missing = defaults.filterKeys { it !in features }
        if (missing.isNotEmpty()) {
            features.putAll(missing)
            manager.save()
        }

        return defaults.mapValues { (name, default) -> features[name] ?: default }
    }
}
