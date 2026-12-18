package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOnePlayer
import com.github.shynixn.mccoroutine.folia.entityDispatcher
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.arguments.LocationArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.api.paper.command.argument.OfflinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.essentials.util.util.getLatestLocation
import dev.slne.surf.core.paper.essentials.util.util.setOfflineLocation
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.OfflinePlayer
import org.bukkit.command.CommandSender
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
    "essentials.admin.help.tpoffline",
    "to <player> | toplayer <player> <target> | tolocation <player> <location>",
    // top level only, as in the former surf-essentials: `<player>`, `<player> <target>`, `<player> <location>`
    shortcutForms = listOf(
        { configureTeleportToOffline() },
        { configureMoveOfflineToPlayer() },
        { configureMoveOfflineToLocation() },
    ),
) {
    subcommand("to") { configureTeleportToOffline() }

    subcommand("toplayer") {
        withPermission(CorePermissions.Essentials.TELEPORT_COMMAND_OFFLINE_OTHERS)
        configureMoveOfflineToPlayer()
    }

    subcommand("tolocation") {
        withPermission(CorePermissions.Essentials.TELEPORT_COMMAND_OFFLINE_OTHERS)
        configureMoveOfflineToLocation()
    }
}

/**
 * `<player> <target>`: moves the offline player to an online one. The others node sits on the
 * target argument, so the form also works as a shortcut form (which must not set a root permission).
 */
private fun CommandAPICommand.configureMoveOfflineToPlayer() {
    offlinePlayerArgument()
    visibleEntitySelectorArgumentOnePlayer("target") {
        withPermission(CorePermissions.Essentials.TELEPORT_COMMAND_OFFLINE_OTHERS)
    }

    anyExecutorSuspend { sender, args ->
        val target: Player by args
        val (name, offlinePlayer) = args.awaitOfflinePlayer(sender)

        sender.sendTranslated("essentials.tpoffline.toplayer-teleporting", "player" to name, "target" to target.name)

        val location = withContext(plugin.entityDispatcher(target)) { target.location }
        moveOfflinePlayer(sender, name, offlinePlayer, location)

        sender.sendTranslated("essentials.tpoffline.toplayer-teleported", "player" to name, "target" to target.name)
    }
}

/** `<player> <location>`: moves the offline player to a location; others node as above. */
private fun CommandAPICommand.configureMoveOfflineToLocation() {
    offlinePlayerArgument()
    withArguments(LocationArgument("location").withPermission(CorePermissions.Essentials.TELEPORT_COMMAND_OFFLINE_OTHERS))

    anyExecutorSuspend { sender, args ->
        val location: Location by args
        val (name, offlinePlayer) = args.awaitOfflinePlayer(sender)
        val coordinates = arrayOf<Pair<String, Any?>>(
            "x" to location.blockX.toString(),
            "y" to location.blockY.toString(),
            "z" to location.blockZ.toString(),
        )

        sender.sendTranslated("essentials.tpoffline.tolocation-teleporting", "player" to name, *coordinates)

        moveOfflinePlayer(sender, name, offlinePlayer, location)

        sender.sendTranslated("essentials.tpoffline.tolocation-teleported", "player" to name, *coordinates)
    }
}

private fun CommandAPICommand.configureTeleportToOffline() {
    offlinePlayerArgument()

    anyExecutorSuspend { sender, args ->
        val self = sender.sourcePlayer()
        val (name, offlinePlayer) = args.awaitOfflinePlayer(sender)

        self.sendTranslated("essentials.tpoffline.to-teleporting", "player" to name)

        val location = offlinePlayer.getLatestLocation()
            ?: sender.failTranslated("essentials.offline.no-data", "player" to name)
        if (!self.teleportAsync(location).await()) sender.failTranslated("essentials.tpoffline.teleport-failed")

        self.sendTranslated("essentials.tpoffline.to-teleported", "player" to name)
    }
}

/**
 * Moves [player] to [location]: through the player data file when they are not on this server,
 * otherwise like a normal teleport (the server would overwrite the file when they leave).
 */
private suspend fun moveOfflinePlayer(sender: CommandSender, name: String, player: OfflinePlayer, location: Location) {
    val online = Bukkit.getPlayer(player.uniqueId)
    if (online != null) {
        if (!online.teleportAsync(location).await()) sender.failTranslated("essentials.tpoffline.teleport-failed")
        return
    }

    if (!player.setOfflineLocation(location)) sender.failTranslated("essentials.offline.no-data", "player" to name)
}

private fun CommandAPICommand.offlinePlayerArgument() = withArguments(OfflinePlayerArgument("player"))

/** The offline player of the `player` argument with their last known name. */
private suspend fun CommandArguments.awaitOfflinePlayer(sender: CommandSender): Pair<String, OfflinePlayer> {
    val player: Deferred<SurfPlayer?> by this
    val surfPlayer = player.await() ?: sender.failTranslated("common.command.player-not-found")
    return surfPlayer.lastKnownNameOrUuid() to Bukkit.getOfflinePlayer(surfPlayer.uuid)
}
