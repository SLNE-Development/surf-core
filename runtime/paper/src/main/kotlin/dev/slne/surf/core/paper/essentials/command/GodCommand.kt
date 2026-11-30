package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction

/** `/surfcore essentials god [players]` */
fun godAction() = PaperAdminAction(
    "god",
    CorePermissions.Essentials.GOD_COMMAND,
    "Macht Spieler unverwundbar oder wieder verwundbar",
    "[players]",
) {
    entitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.GOD_COMMAND_OTHER)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)

        // Every target follows the first one, so a group ends up in the same state.
        val invulnerable = !players.first().isInvulnerable
        val state = if (invulnerable) "unverwundbar." else "verwundbar."

        for (player in players) {
            player.runOwned { it.isInvulnerable = invulnerable }

            player.sendText {
                appendSuccessPrefix()
                success("Du bist nun ")
                variableValue(state)
            }
        }

        sender.sendTargetSummary(players) {
            appendSuccessPrefix()
            targets(players)
            success(" ${players.inflect("ist", "sind")} nun ")
            variableValue(state)
        }
    }
}
