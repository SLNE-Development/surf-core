package dev.slne.surf.core.minestom.essentials.config

import dev.slne.surf.api.core.config.SpongeYmlConfigClass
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
 * The essentials `config.yml` of a Minestom server. Minestom has no world spawn, so `/spawn` uses
 * [spawn], or the entry of [instances] for the player's instance (keyed by instance UUID or by
 * dimension name, e.g. `minecraft:overworld`).
 */
@ConfigSerializable
data class EssentialsConfig(
    val spawn: SpawnPoint = SpawnPoint(),
    val instances: Map<String, SpawnPoint> = emptyMap(),
) {
    fun spawnOf(instance: Instance): Pos =
        (instances[instance.uuid.toString()] ?: instances[instance.dimensionName] ?: spawn).toPos()
}

private lateinit var provider: SpongeYmlConfigClass<EssentialsConfig>

val essentialsConfig: EssentialsConfig get() = provider.getConfig()

/** Loads `config.yml` from [dataPath], writing the defaults if it does not exist yet. */
fun initEssentialsConfig(dataPath: Path) {
    provider = object : SpongeYmlConfigClass<EssentialsConfig>(EssentialsConfig::class.java, dataPath, "config.yml") {}
    provider.init()
}
