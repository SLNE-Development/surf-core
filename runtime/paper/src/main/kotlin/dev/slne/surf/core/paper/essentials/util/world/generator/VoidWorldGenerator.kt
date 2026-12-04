package dev.slne.surf.core.paper.essentials.util.world.generator

import dev.slne.surf.core.paper.plugin
import java.io.File
import java.util.*
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.generator.ChunkGenerator

object VoidWorldGenerator : ChunkGenerator() {
    override fun canSpawn(world: World, x: Int, z: Int) = true
    override fun getFixedSpawnLocation(world: World, random: Random) =
        Location(world, 0.5, 100.0, 0.5)

    private val GENERATOR_NAME = "${plugin.name}:${VoidWorldGenerator::class.java.simpleName}"

    /**
     * The server's `bukkit.yml`: relative to the working directory of the server (Paper's default
     * of `--bukkit-settings`), not to the world container, which may live elsewhere.
     */
    private fun bukkitYml(): File = File("bukkit.yml").absoluteFile

    fun addGeneratorToBukkitYml(worldName: String) {
        val bukkitYmlFile = bukkitYml()
        if (!bukkitYmlFile.exists()) {
            plugin.logger.warning("${bukkitYmlFile.path} not found: the void generator of $worldName is not stored")
            return
        }

        val config = YamlConfiguration.loadConfiguration(bukkitYmlFile)

        config.set("worlds.$worldName.generator", GENERATOR_NAME)
        config.save(bukkitYmlFile)
    }

    fun removeGeneratorFromBukkitYml(worldName: String) {
        val bukkitYmlFile = bukkitYml()
        if (!bukkitYmlFile.exists()) {
            return
        }

        val config = YamlConfiguration.loadConfiguration(bukkitYmlFile)

        if (config.contains("worlds.$worldName")) {
            config.set("worlds.$worldName", null)

            config.save(bukkitYmlFile)
        }
    }
}

