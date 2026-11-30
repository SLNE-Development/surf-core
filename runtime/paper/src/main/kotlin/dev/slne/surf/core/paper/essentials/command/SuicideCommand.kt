package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers
import dev.slne.surf.core.core.client.i18n.sendTranslated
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

            if (self) {
                player.sendTranslated("essentials.suicide.self")
            } else {
                player.sendTranslated("essentials.suicide.target", "sender" to sender.name)
            }
        }

        sender.sendTargetSummary(players, "essentials.suicide.summary")
    }
}

private fun kill(player: Player) {
    player.inventory.clear()
    player.exp = 0.0f
    player.health = 0.0
    player.sendHealthUpdate()
}
