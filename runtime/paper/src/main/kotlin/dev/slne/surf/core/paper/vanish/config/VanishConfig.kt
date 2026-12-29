package dev.slne.surf.core.paper.vanish.config

import dev.slne.surf.core.core.client.config.FileConfig
import dev.slne.surf.core.core.client.config.FileConfigs
import java.nio.file.Path
import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The vanish config, in `vanish/config.yml` on each server. Read on every use, so a reload applies
 * at once.
 */
@ConfigSerializable
data class VanishConfig(
    val spoofConnectionMessages: Boolean = true
)

private const val FEATURE = "vanish"

private lateinit var file: FileConfig<VanishConfig>

val vanishConfig: VanishConfig get() = file.value

suspend fun initVanishConfig(dataPath: Path) {
    file = FileConfigs.register(FEATURE, dataPath.resolve("config.yml"))
}

/** Reads the file again; `false` when that failed and the previous config stays active. */
suspend fun reloadVanishConfig(): Boolean = file.reload()
