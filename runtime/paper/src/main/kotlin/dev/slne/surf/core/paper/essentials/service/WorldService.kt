package dev.slne.surf.core.paper.essentials.service

import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import dev.slne.surf.api.paper.SurfApiPaper
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.paper.essentials.command.argument.world.WorldTypeArgument
import dev.slne.surf.core.paper.essentials.command.argument.world.worldPath
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.util.util.isFolia
import dev.slne.surf.core.paper.essentials.util.world.INVALID_WORLD_FOLDER_NAME_KEY
import dev.slne.surf.core.paper.essentials.util.world.generator.VoidWorldGenerator
import dev.slne.surf.core.paper.essentials.util.world.invalidWorldFolderNamePlaceholder
import dev.slne.surf.core.paper.essentials.util.world.isValidWorldFolderName
import dev.slne.surf.core.paper.essentials.util.world.unloadCanvasWorld
import dev.slne.surf.core.paper.plugin
import io.canvasmc.canvas.WorldUnloadResult
import java.io.IOException
import java.util.logging.Level
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.await
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.bukkit.Bukkit
import org.bukkit.GameRules
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.command.CommandSender

object WorldService {
    fun isLocked(world: World): Boolean =
        EssentialsKeys.WORLD.get(world.persistentDataContainer, EssentialsKeys.WORLD_ACCESS) ?: false

    fun lock(world: World) =
        EssentialsKeys.WORLD.set(world.persistentDataContainer, EssentialsKeys.WORLD_ACCESS, true)

    fun unlock(world: World) =
        EssentialsKeys.WORLD.set(world.persistentDataContainer, EssentialsKeys.WORLD_ACCESS, false)

    /** Moves a lock written by surf-core 3.0.x to the current key (see [EssentialsKeys]). */
    fun migrateKeys(world: World) {
        EssentialsKeys.WORLD.migrate(world.persistentDataContainer)
    }

    /** Creates a world (Paper only; the command refuses on Folia). Fails the command on errors. */
    fun create(
        sender: CommandSender,
        name: String,
        environment: World.Environment?,
        type: WorldTypeArgument.WorldType?,
        generateStructures: Boolean?,
        hardcore: Boolean?,
        seed: Long?,
    ) {
        if (Bukkit.getServer().isFolia()) sender.failTranslated("essentials.world-service.create-folia")
        if (!isValidWorldFolderName(name)) {
            sender.failTranslated(INVALID_WORLD_FOLDER_NAME_KEY, invalidWorldFolderNamePlaceholder)
        }
        if (Bukkit.getWorld(name) != null) sender.failTranslated("essentials.world-service.already-exists")

        val creator = WorldCreator(name)

        environment?.let { creator.environment(it) }
        type?.let { creator.type(it.vanilla()) }
        generateStructures?.let { creator.generateStructures(it) }
        hardcore?.let { creator.hardcore(it) }
        seed?.let { creator.seed(it) }
        // The creator is read by createWorld(): the generator must be set before.
        if (type == WorldTypeArgument.WorldType.VOID) creator.generator(VoidWorldGenerator)

        sender.sendTranslated("essentials.world-service.creating")

        val world = creator.createWorld() ?: sender.failTranslated("essentials.world-service.create-failed")

        world.setGameRule(GameRules.LOCATOR_BAR, false)
        world.setGameRule(GameRules.ADVANCE_TIME, false)
        world.setGameRule(GameRules.ADVANCE_WEATHER, false)

        // Later starts load the world with the generator named in bukkit.yml.
        if (type == WorldTypeArgument.WorldType.VOID) VoidWorldGenerator.addGeneratorToBukkitYml(name)

        sender.sendTranslated("essentials.world-service.created", "world" to world.name)
    }

    /** Loads the world in [name] (Paper only). Fails the command on errors. */
    fun load(sender: CommandSender, name: String) {
        if (Bukkit.getServer().isFolia()) sender.failTranslated("essentials.world-service.load-folia")

        val file = worldPath.resolve(name)
        if (!file.exists() || !file.isDirectory) sender.failTranslated("essentials.world-service.not-found")
        if (Bukkit.getWorld(name) != null) sender.failTranslated("essentials.world-service.already-loaded")

        sender.sendTranslated("essentials.world-service.loading")

        val world = runCatching { WorldCreator(name).createWorld() }
            .getOrElse { sender.failTranslated("essentials.world-service.load-failed", "code" to "LOAD_ERR_CATCH") }
            ?: sender.failTranslated("essentials.world-service.load-failed", "code" to "LOAD_ERR_NULL")

        sender.sendTranslated("essentials.world-service.loaded", "world" to world.name)
    }

    /** Whether [world] is the main world or its nether or end, which the server cannot do without. */
    fun isMainWorld(world: World): Boolean {
        val main = Bukkit.getWorlds().firstOrNull() ?: return false
        return isMainWorldName(world.name, main.name)
    }

    suspend fun unload(sender: CommandSender, world: World) {
        if (isMainWorld(world)) sender.failTranslated("essentials.world-service.main-world")
        evacuate(sender, world)

        sender.sendTranslated("essentials.world-service.unloading")
        if (!unloadWorld(world)) sender.failTranslated("essentials.world-service.unload-failed")

        sender.sendTranslated("essentials.world-service.unloaded", "world" to world.name)
    }

    /**
     * Unloads [world] and deletes its folder. The command asks for a confirmation first and never
     * reaches this for the main worlds; the files are deleted off the server thread.
     */
    @OptIn(ExperimentalPathApi::class)
    suspend fun delete(sender: CommandSender, world: World) {
        if (isMainWorld(world)) sender.failTranslated("essentials.world-service.main-world")
        val path = world.worldPath
        val name = world.name
        if (!path.exists() || !path.isDirectory()) sender.failTranslated("essentials.world-service.not-found")

        evacuate(sender, world)
        if (!unloadWorld(world)) sender.failTranslated("essentials.world-service.unload-failed")

        try {
            withContext(Dispatchers.IO) { path.deleteRecursively() }
        } catch (e: IOException) {
            plugin.logger.log(Level.WARNING, "Could not delete the folder of the world $name", e)
            sender.failTranslated("essentials.world-service.delete-failed", "world" to name)
        }
        VoidWorldGenerator.removeGeneratorFromBukkitYml(name)

        sender.sendTranslated("essentials.world-service.deleted", "world" to name)
    }

    /** Teleports every player out of [world] to the spawn of the main world; fails if one stays. */
    private suspend fun evacuate(sender: CommandSender, world: World) {
        val overworld = Bukkit.getWorlds().firstOrNull()
            ?: sender.failTranslated("essentials.world-service.no-overworld")
        val spawnLocation = withContext(plugin.globalRegionDispatcher) { overworld.spawnLocation }

        sender.sendTranslated("essentials.world-service.teleporting-players")

        val semaphore = Semaphore(64)
        val moved = coroutineScope {
            playersIn(world).map { player ->
                async { semaphore.withPermit { player.teleportAsync(spawnLocation).await() } }
            }.awaitAll()
        }
        if (moved.any { !it }) sender.failTranslated("essentials.world-service.players-remaining")
    }

    private suspend fun unloadWorld(world: World): Boolean =
        if (SurfApiPaper.isCanvasMc) {
            world.unloadCanvasWorld() == WorldUnloadResult.SUCCESS
        } else {
            @Suppress("removal", "DEPRECATION")
            Bukkit.unloadWorld(world, true)
        }

    /** The players in [world], without its player list (which belongs to other threads on Folia). */
    private fun playersIn(world: World) = Bukkit.getOnlinePlayers().filter { it.world == world }
}

/** Whether [name] is the world [main] or its nether or end (Bukkit names them `<main>_nether`, `<main>_the_end`). */
internal fun isMainWorldName(name: String, main: String): Boolean =
    name == main || name == "${main}_nether" || name == "${main}_the_end"
