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
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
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

    fun create(
        sender: CommandSender,
        name: String,
        environment: World.Environment?,
        type: WorldTypeArgument.WorldType?,
        generateStructures: Boolean?,
        hardcore: Boolean?,
        seed: Long?,
    ) {
        if (Bukkit.getServer().isFolia()) {
            sender.sendTranslated("essentials.world-service.create-folia")
            return
        }

        if (!isValidWorldFolderName(name)) {
            sender.sendTranslated(INVALID_WORLD_FOLDER_NAME_KEY, invalidWorldFolderNamePlaceholder)
            return
        }

        if (Bukkit.getWorld(name) != null) {
            sender.sendTranslated("essentials.world-service.already-exists")
            return
        }

        val creator = WorldCreator(name)

        environment?.let { creator.environment(it) }
        type?.let { creator.type(it.vanilla()) }
        generateStructures?.let { creator.generateStructures(it) }
        hardcore?.let { creator.hardcore(it) }
        seed?.let { creator.seed(it) }

        sender.sendTranslated("essentials.world-service.creating")

        val world = creator.createWorld() ?: run {
            sender.sendTranslated("essentials.world-service.create-failed")
            return
        }

        world.setGameRule(GameRules.LOCATOR_BAR, false)
        world.setGameRule(GameRules.ADVANCE_TIME, false)
        world.setGameRule(GameRules.ADVANCE_WEATHER, false)

        if (type == WorldTypeArgument.WorldType.VOID) {
            creator.generator(VoidWorldGenerator)
            VoidWorldGenerator.addGeneratorToBukkitYml(name)
        }

        sender.sendTranslated("essentials.world-service.created", "world" to world.name)
    }

    fun load(sender: CommandSender, name: String) {
        if (Bukkit.getServer().isFolia()) {
            sender.sendTranslated("essentials.world-service.load-folia")
            return
        }

        val file = worldPath.resolve(name)
        if (!file.exists() || !file.isDirectory) {
            sender.sendTranslated("essentials.world-service.not-found")
            return
        }

        if (Bukkit.getWorld(name) != null) {
            sender.sendTranslated("essentials.world-service.already-loaded")
            return
        }

        sender.sendTranslated("essentials.world-service.loading")

        val world = runCatching {
            WorldCreator(name).createWorld() ?: run {
                sender.sendTranslated("essentials.world-service.load-failed", "code" to "LOAD_ERR_NULL")
                return
            }
        }.getOrNull() ?: run {
            sender.sendTranslated("essentials.world-service.load-failed", "code" to "LOAD_ERR_CATCH")
            return
        }

        sender.sendTranslated("essentials.world-service.loaded", "world" to world.name)
    }

    suspend fun unload(sender: CommandSender, world: World) {
        val overworld = Bukkit.getWorlds().firstOrNull()
            ?: sender.failTranslated("essentials.world-service.no-overworld")
        val overworldSpawn = withContext(plugin.globalRegionDispatcher) { overworld.spawnLocation }

        sender.sendTranslated("essentials.world-service.teleporting-players")

        val semaphore = Semaphore(64)
        coroutineScope {
            playersIn(world).forEach {
                launch {
                    semaphore.withPermit {
                        it.teleportAsync(overworldSpawn).await()
                    }
                }
            }
        }

        sender.sendTranslated("essentials.world-service.unloading")

        val result: Boolean = if (SurfApiPaper.isCanvasMc) {
            val result = world.unloadCanvasWorld()
            result == WorldUnloadResult.SUCCESS
        } else {
            @Suppress("removal", "DEPRECATION")
            Bukkit.unloadWorld(world, true)
        }

        if (!result) {
            sender.sendTranslated("essentials.world-service.unload-failed")
        } else {
            sender.sendTranslated("essentials.world-service.unloaded", "world" to world.name)
        }
    }

    @OptIn(ExperimentalPathApi::class)
    suspend fun delete(sender: CommandSender, world: World) {
        val overworld = Bukkit.getWorlds().firstOrNull()
            ?: sender.failTranslated("essentials.world-service.no-overworld")
        val spawnLocation = withContext(plugin.globalRegionDispatcher) { overworld.spawnLocation }

        val semaphore = Semaphore(64)
        coroutineScope {
            playersIn(world).forEach { player ->
                launch {
                    semaphore.withPermit {
                        player.teleportAsync(spawnLocation).await()
                    }
                }
            }
        }

        val result = if (SurfApiPaper.isCanvasMc) {
            val result = world.unloadCanvasWorld()
            result == WorldUnloadResult.SUCCESS
        } else {
            @Suppress("removal", "DEPRECATION")
            Bukkit.unloadWorld(world, true)
        }

        if (!result) {
            sender.sendTranslated("essentials.world-service.unload-failed")
        } else {
            val path = world.worldPath
            if (!path.exists() || !path.isDirectory()) {
                sender.sendTranslated("essentials.world-service.not-found")
                return
            }

            path.deleteRecursively()
            VoidWorldGenerator.removeGeneratorFromBukkitYml(world.name)

            sender.sendTranslated("essentials.world-service.deleted", "world" to world.name)
        }
    }

    /** The players in [world], without its player list (which belongs to other threads on Folia). */
    private fun playersIn(world: World) = Bukkit.getOnlinePlayers().filter { it.world == world }
}
