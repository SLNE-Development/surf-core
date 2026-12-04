package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.essentials.service.GodService

/** `/surfcore essentials god [players]` */
fun godAction() = PaperAdminAction(
    "god",
    CorePermissions.Essentials.GOD_COMMAND,
    "essentials.admin.help.god",
    "[players]",
) {
    visibleEntitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.GOD_COMMAND_OTHER)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)

        // Every target follows the first one, so a group ends up in the same state.
        val invulnerable = !players.first().isInvulnerable

        for (player in players) {
            val selfGranted = sender.isIssuedBy(player)
            player.runOwned { GodService.setGod(it, invulnerable, selfGranted) }

            player.sendTranslated(if (invulnerable) "essentials.god.enabled" else "essentials.god.disabled")
        }

        sender.sendTargetSummary(
            players,
            if (invulnerable) "essentials.god.summary-enabled" else "essentials.god.summary-disabled",
        )
    }
}
