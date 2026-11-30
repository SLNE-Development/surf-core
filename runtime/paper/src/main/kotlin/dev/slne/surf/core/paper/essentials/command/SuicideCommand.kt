package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.entity.Player

/** `/suicide [players]` */
fun suicideCommand() = commandAPICommand("suicide") {
    withPermission(CorePermissions.Essentials.SUICIDE_COMMAND)
    entitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.SUICIDE_COMMAND_OTHERS)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)
        val self = sender.targetsOnlySelf(players)

        for (player in players) {
            player.runOwned(::kill)

            player.sendText {
                appendSuccessPrefix()
                if (self) {
                    success("Du wurdest auf tragische Weise getötet!")
                } else {
                    success("${sender.name} starb auf tragischer Weise.")
                }
            }
        }

        sender.sendTargetSummary(players) {
            appendSuccessPrefix()
            targets(players)
            success(" ${players.inflect("starb", "starben")} auf tragische Weise.")
        }
    }
}

private fun kill(player: Player) {
    player.inventory.clear()
    player.exp = 0.0f
    player.health = 0.0
    player.sendHealthUpdate()
}
