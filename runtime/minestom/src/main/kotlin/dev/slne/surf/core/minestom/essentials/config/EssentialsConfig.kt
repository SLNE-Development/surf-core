package dev.slne.surf.core.minestom.essentials.config

import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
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
 * The spawn handling of essentials on Minestom, stored in the config store as feature
 * `essentials`, section `minestom` (usually set per server: `--server <name>`). Minestom has no
 * world spawn, so `/spawn` uses [spawn], or the entry of [instances] for the player's instance
 * (keyed by instance UUID or by dimension name, e.g. `minecraft:overworld`).
 */
@ConfigSerializable
data class EssentialsConfig(
    val spawn: SpawnPoint = SpawnPoint(),
    val instances: Map<String, SpawnPoint> = emptyMap(),
) {
    fun spawnOf(instance: Instance): Pos =
        (instances[instance.uuid.toString()] ?: instances[instance.dimensionName] ?: spawn).toPos()
}

private lateinit var stored: StoredConfig<EssentialsConfig>

/** The current config; read on every use, so edits apply at runtime. */
val essentialsConfig: EssentialsConfig get() = stored.value

/** Registers the config; the former `config.yml` in [dataPath] is migrated once. */
suspend fun initEssentialsConfig(dataPath: Path) {
    stored = ConfigStore.register("essentials", section = "minestom", legacyFile = dataPath.resolve("config.yml"))
}
