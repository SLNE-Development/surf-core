package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.jorel.commandapi.kotlindsl.worldArgument
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.Bukkit
import org.bukkit.World
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/** `list [uuids]` like vanilla (names, optionally with UUIDs); essentials adds `list <world>`. */
fun listCommand() = commandTree("list") {
    withPermission(CorePermissions.Essentials.LIST_COMMAND)
    anyExecutor { executor, _ -> sendServerList(executor, withUuids = false) }

    literalArgument("uuids") {
        anyExecutor { executor, _ -> sendServerList(executor, withUuids = true) }
    }

    worldArgument("world") {
        withPermission(CorePermissions.Essentials.LIST_COMMAND_WORLD)
        anyExecutor { executor, args ->
            val world: World by args
            val players = world.players.visibleTo(executor)

            if (players.isEmpty()) {
                executor.sendText {
                    appendErrorPrefix()
                    error("In der Welt ")
                    variableValue(world.name)
                    error(" sind aktuell keine Spieler online.")
                }
                return@anyExecutor
            }

            executor.sendText {
                appendInfoPrefix()
                info("In der Welt ")
                variableValue(world.name)
                info(" sind aktuell ")
                variableValue(players.size)
                info(" Spieler online: ")
                variableValue(formatPlayerNames(players.map { it.name }))
            }
        }
    }
}

private fun sendServerList(executor: CommandSender, withUuids: Boolean) {
    val players = Bukkit.getOnlinePlayers().visibleTo(executor)

    executor.sendText {
        appendInfoPrefix()
        info("Es sind aktuell ")
        variableValue(players.size)
        info(" von maximal ")
        variableValue(Bukkit.getMaxPlayers())
        info(" Spielern online")
        if (players.isEmpty()) {
            info(".")
        } else {
            info(": ")
            variableValue(
                formatPlayerNames(players.map { if (withUuids) "${it.name} (${it.uniqueId})" else it.name })
            )
        }
    }
}

/** Vanished players stay hidden from players who cannot see them. */
private fun Collection<Player>.visibleTo(executor: CommandSender): List<Player> {
    val viewer = executor.vanillaSourceCallee() as? Player ?: return toList()
    return filter { viewer.canSee(it) }
}

/** Vanilla joins the names with ", " in join order. */
private fun formatPlayerNames(names: List<String>): String = names.joinToString(", ")
