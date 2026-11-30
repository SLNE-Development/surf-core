package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.arguments.BooleanArgument
import dev.jorel.commandapi.arguments.LongArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.pagination.Pagination
import dev.slne.surf.api.paper.SurfApiPaper
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.essentials.command.argument.world.WorldEnvironmentArgument
import dev.slne.surf.core.paper.essentials.command.argument.world.WorldFoldersArgument
import dev.slne.surf.core.paper.essentials.command.argument.world.WorldTypeArgument
import dev.slne.surf.core.paper.essentials.command.argument.world.WorldsArgument
import dev.slne.surf.core.paper.essentials.service.WorldService
import dev.slne.surf.core.paper.essentials.util.util.isFolia
import dev.slne.surf.core.paper.essentials.util.world.INVALID_WORLD_FOLDER_NAME
import dev.slne.surf.core.paper.essentials.util.world.isValidWorldFolderName
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.TextDecoration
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
    "Verwaltet die Welten dieses Servers",
    "list | join|delete|unload|lock|unlock <world> | create <name> [environment] [type] [structures] [hardcore] [seed] | load <folder>",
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
            val player = sender.sourcePlayer()

            player.sendText {
                appendInfoPrefix()
                info("Du wirst in die Welt ")
                variableValue(world.name)
                info(" teleportiert...")
            }

            player.teleportAsync(world.spawnLocation).thenRun {
                player.sendText {
                    appendSuccessPrefix()
                    success("Du wurdest in die Welt ")
                    variableValue(world.name)
                    success(" teleportiert.")
                }
            }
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
            failOnFolia()

            if (!isValidWorldFolderName(name)) {
                failCommand(INVALID_WORLD_FOLDER_NAME)
            }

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

        // Deleting a world may take longer than an interactive call.
        anyExecutorSuspend(timeout = null) { sender, args ->
            val world: World by args
            failOnFolia()
            WorldService.delete(sender, world)
        }
    }

    subcommand("load") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_LOAD)
        withArguments(WorldFoldersArgument("folder"))

        anyExecutor { sender, args ->
            val folder: String by args
            failOnFolia()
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
            failOnFoliaWithoutCanvas()

            if (WorldService.isLocked(world)) {
                failCommand("Die Welt ist bereits gesperrt.")
            }

            WorldService.lock(world)
            sender.sendText {
                appendSuccessPrefix()
                success("Die Welt ")
                variableValue(world.name)
                success(" wurde gesperrt.")
            }
        }
    }

    subcommand("unlock") {
        withPermission(CorePermissions.Essentials.WORLD_COMMAND_UNLOCK)
        worldArgument()

        anyExecutor { sender, args ->
            val world: World by args
            failOnFoliaWithoutCanvas()

            if (!WorldService.isLocked(world)) {
                failCommand("Die Welt ist nicht gesperrt.")
            }

            WorldService.unlock(world)
            sender.sendText {
                appendSuccessPrefix()
                success("Die Welt ")
                variableValue(world.name)
                success(" wurde entsperrt.")
            }
        }
    }
}

private fun CommandAPICommand.worldArgument() = withArguments(WorldsArgument("world"))

private fun failOnFolia() {
    if (Bukkit.getServer().isFolia()) {
        failCommand("Dieser Befehl wird auf Folia-Servern nicht unterstützt.")
    }
}

private fun failOnFoliaWithoutCanvas() {
    if (Bukkit.getServer().isFolia() && !SurfApiPaper.isCanvasMc) {
        failCommand("Dieser Befehl wird auf Folia-Non-Canvas-Servern nicht unterstützt.")
    }
}

private fun listWorlds(sender: CommandSender) {
    val worlds = Bukkit.getWorlds()

    if (worlds.isEmpty()) {
        failCommand("Es sind keine Welten geladen.")
    }

    val worldData = worlds.map { WorldData(it.name, WorldService.isLocked(it)) }

    val pagination = Pagination<WorldData> {
        title {
            primary("Geladene Welten".toSmallCaps(), TextDecoration.BOLD)
        }

        rowRenderer { row, _ ->
            listOf(
                buildText {
                    darkSpacer(">")
                    appendSpace()
                    variableValue(row.worldName)
                    appendSpace()
                    spacer("(")
                    if (row.isLocked) {
                        error("Gesperrt".toSmallCaps())
                    } else {
                        success("Entsperrt".toSmallCaps())
                    }
                    spacer(")")
                    hoverEvent(buildText {
                        info("Klicke, um dich zu teleportieren.")
                    })
                    clickEvent(ClickEvent.callback {
                        val world = Bukkit.getWorld(row.worldName)

                        if (world == null) {
                            sender.sendText {
                                appendErrorPrefix()
                                error("Die Welt ${row.worldName} ist nicht mehr geladen.")
                            }
                            return@callback
                        }

                        val player = it as? Player ?: run {
                            sender.sendText {
                                appendErrorPrefix()
                                error("Du musst ein Spieler sein, um teleportiert zu werden.")
                            }
                            return@callback
                        }

                        player.sendText {
                            appendInfoPrefix()
                            info("Du wirst in die Welt ")
                            variableValue(world.name)
                            info(" teleportiert...")
                        }

                        player.teleportAsync(world.spawnLocation).thenRun {
                            player.sendText {
                                appendSuccessPrefix()
                                success("Du wurdest in die Welt ")
                                variableValue(world.name)
                                success(" teleportiert.")
                            }
                        }
                    })
                }
            )
        }
    }

    sender.sendText {
        appendInfoPrefix()
        info("Es sind insgesamt ")
        variableValue(worlds.size.toString())
        info(" Welt(en) geladen:")
        appendNewline()
        append(pagination.renderComponent(worldData))
    }
}

private data class WorldData(
    val worldName: String,
    val isLocked: Boolean
)
