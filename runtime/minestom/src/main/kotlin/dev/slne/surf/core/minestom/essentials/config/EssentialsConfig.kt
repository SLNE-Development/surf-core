package dev.slne.surf.core.minestom.essentials.config

import dev.slne.surf.core.core.client.config.FileConfig
import dev.slne.surf.core.core.client.config.FileConfigs
import java.nio.file.Path
import net.minestom.server.coordinate.Pos
import net.minestom.server.instance.Instance
import org.spongepowered.configurate.objectmapping.ConfigSerializable

/** A spawn position in the essentials `config.yml`. */
@ConfigSerializable
data class SpawnPoint(
    val x: Double = 0.5,
    val y: Double = 64.0,
    val z: Double = 0.5,
    val yaw: Float = 0f,
    val pitch: Float = 0f,
) {
    fun toPos() = Pos(x, y, z, yaw, pitch)
}

/**
 * The spawn handling of essentials on Minestom, in `essentials/config.yml` on each server. Minestom
 * has no world spawn, so `/spawn` uses [spawn], or the entry of [instances] for the player's
 * instance (keyed by instance UUID or by dimension name, e.g. `minecraft:overworld`).
 */
@ConfigSerializable
data class EssentialsConfig(
    val spawn: SpawnPoint = SpawnPoint(),
    val instances: Map<String, SpawnPoint> = emptyMap(),
) {
    fun spawnOf(instance: Instance): Pos =
        (instances[instance.uuid.toString()] ?: instances[instance.dimensionName] ?: spawn).toPos()
}

private lateinit var file: FileConfig<EssentialsConfig>

/** The current config; read on every use, so a reload applies at once. */
val essentialsConfig: EssentialsConfig get() = file.value

/** Loads `config.yml` in [dataPath]. */
suspend fun initEssentialsConfig(dataPath: Path) {
    file = FileConfigs.register("essentials", dataPath.resolve("config.yml"), section = "minestom")
}

/** Reads the file again; `false` when that failed and the previous config stays active. */
suspend fun reloadEssentialsConfig(): Boolean = file.reload()
