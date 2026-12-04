package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.vanish.util.maySee
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.literalArgument
import dev.jorel.commandapi.kotlindsl.worldArgument
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.Component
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
            // Not world.players: on Folia the world's player list belongs to other threads.
            val players = Bukkit.getOnlinePlayers().filter { it.world == world }.visibleTo(executor)

            if (players.isEmpty()) {
                executor.sendTranslated("essentials.list.world-empty", "world" to world.name)
                return@anyExecutor
            }

            executor.sendTranslated(
                "essentials.list.world",
                "world" to world.name,
                "count" to players.size,
                "players" to playerNames(executor, players, withUuids = false),
            )
        }
    }
}

private fun sendServerList(executor: CommandSender, withUuids: Boolean) {
    val players = Bukkit.getOnlinePlayers().visibleTo(executor)

    if (players.isEmpty()) {
        executor.sendTranslated("essentials.list.server-empty", "count" to 0, "max" to Bukkit.getMaxPlayers())
        return
    }

    executor.sendTranslated(
        "essentials.list.server",
        "count" to players.size,
        "max" to Bukkit.getMaxPlayers(),
        "players" to playerNames(executor, players, withUuids),
    )
}

/** The players in join order, joined with ", " like vanilla, optionally with their UUIDs. */
private fun playerNames(executor: CommandSender, players: List<Player>, withUuids: Boolean): Component =
    players.joinToComponent {
        if (withUuids) {
            executor.translate("essentials.list.entry-uuid", "player" to it.name, "uuid" to it.uniqueId.toString())
        } else {
            executor.translate("essentials.list.entry", "player" to it.name)
        }
    }

/** Vanished players stay hidden from players who may not see them (the network vanish rule). */
private fun Collection<Player>.visibleTo(executor: CommandSender): List<Player> {
    val viewer = executor.commandSourceCallee() as? Player ?: return toList()
    return filter { viewer.maySee(it.uniqueId) }
}
