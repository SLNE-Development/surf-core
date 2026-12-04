package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.essentials.service.flyService

/** `/surfcore essentials fly [players]` */
fun flyAction() = PaperAdminAction(
    "fly",
    CorePermissions.Essentials.FLY_COMMAND,
    "essentials.admin.help.fly",
    "[players]",
) { configureFly() }

/** The shortcut `/fly [players]`. */
fun flyCommand() = commandAPICommand("fly") {
    withPermission(CorePermissions.Essentials.FLY_COMMAND)
    configureFly()
}

private fun CommandAPICommand.configureFly() {
    visibleEntitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.FLY_COMMAND_OTHERS)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)

        // Every target follows the first one, so a group ends up in the same state.
        val allowFlight = !flyService.isFlyEnabled(players.first())

        for (player in players) {
            val selfGranted = sender.isIssuedBy(player)
            player.runOwned { flyService.setFlying(it, allowFlight, save = true, selfGranted = selfGranted) }

            player.sendTranslated(if (allowFlight) "essentials.fly.enabled" else "essentials.fly.disabled")
        }

        sender.sendTargetSummary(
            players,
            if (allowFlight) "essentials.fly.summary-enabled" else "essentials.fly.summary-disabled",
        )
    }
}
