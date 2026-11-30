package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.essentials.service.flyService

/** `/surfcore essentials fly [players]` */
fun flyAction() = PaperAdminAction(
    "fly",
    CorePermissions.Essentials.FLY_COMMAND,
    "Schaltet das Fliegen um",
    "[players]",
) { configureFly() }

/** The shortcut `/fly [players]`. */
fun flyCommand() = commandAPICommand("fly") {
    withPermission(CorePermissions.Essentials.FLY_COMMAND)
    configureFly()
}

private fun CommandAPICommand.configureFly() {
    entitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.FLY_COMMAND_OTHERS)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)

        // Every target follows the first one, so a group ends up in the same state.
        val allowFlight = !players.first().allowFlight

        for (player in players) {
            player.runOwned { flyService.setFlying(it, allowFlight, save = true) }

            player.sendText {
                appendSuccessPrefix()
                success(if (allowFlight) "Du kannst nun fliegen." else "Du kannst nun nicht mehr fliegen.")
            }
        }

        sender.sendTargetSummary(players) {
            appendSuccessPrefix()
            targets(players)
            success(" ${players.inflect("kann", "können")} nun ")
            success(if (allowFlight) "fliegen." else "nicht mehr fliegen.")
        }
    }
}
