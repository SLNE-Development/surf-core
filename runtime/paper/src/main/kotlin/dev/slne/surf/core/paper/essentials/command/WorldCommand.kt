package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.arguments.BooleanArgument
import dev.jorel.commandapi.arguments.LongArgument
import dev.jorel.commandapi.arguments.MultiLiteralArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.paper.SurfApiPaper
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.essentials.command.argument.world.WorldEnvironmentArgument
import dev.slne.surf.core.paper.essentials.command.argument.world.WorldFoldersArgument
import dev.slne.surf.core.paper.essentials.command.argument.world.WorldTypeArgument
import dev.slne.surf.core.paper.essentials.command.argument.world.WorldsArgument
import dev.slne.surf.core.paper.essentials.service.WorldService
import dev.slne.surf.core.paper.essentials.util.util.isFolia
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.Bukkit
import org.bukkit.World
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * `/surfcore essentials world list|join|create|delete|load|unload|lock|unlock …`: manages the
 * worlds of this server.
 */
fun worldAction() = PaperAdminAction(
    "world",
    CorePermissions.Essentials.WORLD_COMMAND,
    "essentials.admin.help.world",
    "list | join|unload|lock|unlock <world> | delete <world> [confirm] | create <name> [environment] [type] [structures] [hardcore] [seed] | load <folder>",
) {
    subcommand("list") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_LIST)
        anyExecutor { sender, _ -> listWorlds(sender) }
    }

    subcommand("join") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_JOIN)
        worldArgument()

        anyExecutor { sender, args ->
            val world: World by args
            teleportToWorld(sender.sourcePlayer(), world)
        }
    }

    subcommand("create") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_CREATE)
        withArguments(StringArgument("name"))
        withOptionalArguments(
            WorldEnvironmentArgument("environment"),
            WorldTypeArgument("type"),
            BooleanArgument("generateStructures"),
            BooleanArgument("hardcore"),
            LongArgument("seed"),
        )

        anyExecutor { sender, args ->
            val name: String by args
            sender.failOnFolia()

            WorldService.create(
                sender,
                name,
                args.getOptional("environment").orElse(null) as World.Environment?,
                args.getOptional("type").orElse(null) as WorldTypeArgument.WorldType?,
                args.getOptional("generateStructures").orElse(null) as Boolean?,
                args.getOptional("hardcore").orElse(null) as Boolean?,
                args.getOptional("seed").orElse(null) as Long?,
            )
        }
    }

    subcommand("delete") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_DELETE)
        worldArgument()
        // Deleting cannot be undone: without the trailing `confirm` the command only asks.
        withOptionalArguments(MultiLiteralArgument(CONFIRM, CONFIRM))

        // Deleting a world may take longer than an interactive call.
        anyExecutorSuspend(timeout = null) { sender, args ->
            val world: World by args
            sender.failOnFolia()
            if (WorldService.isMainWorld(world)) sender.failTranslated("essentials.world-service.main-world")

            if (args.getOptional(CONFIRM).isEmpty) {
                val command = "/surfcore essentials world delete ${world.name} $CONFIRM"
                sender.sendTranslated(
                    "essentials.world.delete-confirm",
                    "world" to world.name,
                    "command" to Component.text(command).clickEvent(ClickEvent.suggestCommand(command)),
                )
                return@anyExecutorSuspend
            }

            WorldService.delete(sender, world)
        }
    }

    subcommand("load") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_LOAD)
        withArguments(WorldFoldersArgument("folder"))

        anyExecutor { sender, args ->
            val folder: String by args
            sender.failOnFolia()
            WorldService.load(sender, folder)
        }
    }

    subcommand("unload") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_UNLOAD)
        worldArgument()

        anyExecutorSuspend(timeout = null) { sender, args ->
            val world: World by args
            WorldService.unload(sender, world)
        }
    }

    subcommand("lock") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_LOCK)
        worldArgument()

        anyExecutor { sender, args ->
            val world: World by args
            sender.failOnFoliaWithoutCanvas()

            if (WorldService.isLocked(world)) {
                sender.failTranslated("essentials.world.already-locked")
            }

            WorldService.lock(world)
            sender.sendTranslated("essentials.world.locked", "world" to world.name)
        }
    }

    subcommand("unlock") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_UNLOCK)
        worldArgument()

        anyExecutor { sender, args ->
            val world: World by args
            sender.failOnFoliaWithoutCanvas()

            if (!WorldService.isLocked(world)) {
                sender.failTranslated("essentials.world.not-locked")
            }

            WorldService.unlock(world)
            sender.sendTranslated("essentials.world.unlocked", "world" to world.name)
        }
    }
}

private const val CONFIRM = "confirm"

private fun CommandAPICommand.worldArgument() = withArguments(WorldsArgument("world"))

private fun CommandSender.failOnFolia() {
    if (Bukkit.getServer().isFolia()) {
        failTranslated("essentials.world.folia-unsupported")
    }
}

private fun CommandSender.failOnFoliaWithoutCanvas() {
    if (Bukkit.getServer().isFolia() && !SurfApiPaper.isCanvasMc) {
        failTranslated("essentials.world.folia-non-canvas-unsupported")
    }
}

private fun teleportToWorld(player: Player, world: World) {
    player.sendTranslated("essentials.world.teleporting", "world" to world.name)

    player.teleportAsync(world.spawnLocation).thenRun {
        player.sendTranslated("essentials.world.teleported", "world" to world.name)
    }
}

private fun listWorlds(sender: CommandSender) {
    val worlds = Bukkit.getWorlds()

    if (worlds.isEmpty()) {
        sender.failTranslated("essentials.world.list-empty")
    }

    val language = sender.language()
    val worldData = worlds.map { WorldData(it.name, WorldService.isLocked(it)) }

    val pagination = translatedPagination<WorldData>(language) {
        title { append(SurfTranslations.translate(language, "essentials.world.list-title")) }

        rowRenderer { row, _ ->
            listOf(
                SurfTranslations.translate(
                    language,
                    "essentials.world.list-entry",
                    "world" to row.worldName,
                    "state" to SurfTranslations.translate(
                        language,
                        if (row.isLocked) "essentials.world.state-locked" else "essentials.world.state-unlocked",
                    ),
                )
                    .hoverEvent(SurfTranslations.translate(language, "essentials.world.list-entry-hover"))
                    .clickEvent(ClickEvent.callback {
                        val world = Bukkit.getWorld(row.worldName)

                        if (world == null) {
                            sender.sendTranslated("essentials.world.no-longer-loaded", "world" to row.worldName)
                            return@callback
                        }

                        val player = it as? Player ?: run {
                            sender.sendTranslated("essentials.world.players-only")
                            return@callback
                        }

                        teleportToWorld(player, world)
                    })
            )
        }
    }

    sender.sendTranslated(
        "essentials.world.list",
        "count" to worlds.size,
        "worlds" to pagination.renderComponent(worldData),
    )
}

private data class WorldData(
    val worldName: String,
    val isLocked: Boolean
)
