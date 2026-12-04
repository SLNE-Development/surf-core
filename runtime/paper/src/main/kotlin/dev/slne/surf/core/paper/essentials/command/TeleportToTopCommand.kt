package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.plugin
import org.bukkit.Bukkit
import org.bukkit.entity.Player

/** `/surfcore essentials top [players]` */
fun topAction() = PaperAdminAction(
    "top",
    CorePermissions.Essentials.TELEPORT_TOP_COMMAND,
    "essentials.admin.help.top",
    "[players]",
) {
    visibleEntitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.TELEPORT_TOP_COMMAND_OTHERS)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)

        for (player in players) {
            teleportToTop(player)

            player.sendTranslated("essentials.top.teleported")
        }

        sender.sendTargetSummary(players, "essentials.top.summary")
    }
}

/** The highest block is read on the thread of its region, which may not be the player's. */
private fun teleportToTop(player: Player) {
    val location = player.location
    Bukkit.getRegionScheduler().run(plugin, location) {
        val top = location.world.getHighestBlockAt(location).location.add(0.5, 1.0, 0.5)
        top.yaw = location.yaw
        top.pitch = location.pitch
        player.teleportAsync(top)
    }
}
