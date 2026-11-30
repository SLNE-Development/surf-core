package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.arguments.LocationArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentOnePlayer
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.paper.command.argument.OfflinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.essentials.util.util.getLatestLocation
import dev.slne.surf.core.paper.essentials.util.util.setOfflineLocation
import kotlinx.coroutines.Deferred
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player

/**
 * `/surfcore essentials tpoffline to <player>` teleports to the last location of an offline player,
 * `… tpoffline toplayer <player> <target>` and `… tpoffline tolocation <player> <location>` move
 * the stored location of an offline player. The action itself takes no arguments: CommandAPI
 * appends nested subcommand literals after the parent's arguments.
 */
fun teleportOfflineAction() = PaperAdminAction(
    "tpoffline",
    CorePermissions.Essentials.TELEPORT_COMMAND_OFFLINE,
    "Teleportiert zu Offline-Spielern oder versetzt sie",
    "to <player> | toplayer <player> <target> | tolocation <player> <location>",
) {
    subcommand("to") { configureTeleportToOffline() }

    subcommand("toplayer") {
        withPermission(CorePermissions.Essentials.TELEPORT_COMMAND_OFFLINE_OTHERS)
        offlinePlayerArgument()
        entitySelectorArgumentOnePlayer("target")

        anyExecutorSuspend { sender, args ->
            val target: Player by args
            val (name, offlinePlayer) = args.awaitOfflinePlayer()

            sender.sendText {
                appendInfoPrefix()
                info("Teleportiere ")
                variableValue(name)
                spacer(" (offline)")
                info(" zu ")
                variableValue(target.name)
                info("...")
            }

            offlinePlayer.setOfflineLocation(target.location)

            sender.sendText {
                appendSuccessPrefix()
                success("Du hast ")
                variableValue(name)
                spacer(" (offline)")
                success(" zu ")
                variableValue(target.name)
                success(" teleportiert.")
            }
        }
    }

    subcommand("tolocation") {
        withPermission(CorePermissions.Essentials.TELEPORT_COMMAND_OFFLINE_OTHERS)
        offlinePlayerArgument()
        withArguments(LocationArgument("location"))

        anyExecutorSuspend { sender, args ->
            val location: Location by args
            val (name, offlinePlayer) = args.awaitOfflinePlayer()

            sender.sendText {
                appendInfoPrefix()
                info("Teleportiere ")
                variableValue(name)
                spacer(" (offline)")
                info(" zu ")
                variableValue("${location.blockX} ${location.blockY} ${location.blockZ}")
                info("...")
            }

            offlinePlayer.setOfflineLocation(location)

            sender.sendText {
                appendSuccessPrefix()
                success("Du hast ")
                variableValue(name)
                spacer(" (offline)")
                success(" zu ")
                variableValue("X: ${location.blockX} Y: ${location.blockY} Z: ${location.blockZ}")
                success(" teleportiert.")
            }
        }
    }
}

private fun CommandAPICommand.configureTeleportToOffline() {
    offlinePlayerArgument()

    anyExecutorSuspend { sender, args ->
        val self = sender.sourcePlayer()
        val (name, offlinePlayer) = args.awaitOfflinePlayer()

        self.sendText {
            appendInfoPrefix()
            info("Teleportiere zu ")
            variableValue(name)
            spacer(" (offline)")
            info("...")
        }

        val location = offlinePlayer.getLatestLocation() ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)
        self.runOwned { it.teleportAsync(location) }

        self.sendText {
            appendSuccessPrefix()
            success("Du wurdest zu ")
            variableValue(name)
            spacer(" (offline)")
            success(" teleportiert.")
        }
    }
}

private fun CommandAPICommand.offlinePlayerArgument() = withArguments(OfflinePlayerArgument("player"))

/** The offline player of the `player` argument with their last known name. */
private suspend fun CommandArguments.awaitOfflinePlayer(): Pair<String, OfflinePlayer> {
    val player: Deferred<SurfPlayer?> by this
    val surfPlayer = player.await() ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)
    return surfPlayer.lastKnownNameOrUuid() to Bukkit.getOfflinePlayer(surfPlayer.uuid)
}
