package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player

/** `/surfcore essentials heal [players]` */
fun healAction() = PaperAdminAction(
    "heal",
    CorePermissions.Essentials.HEAL_COMMAND,
    "Heilt Spieler und stillt ihren Hunger",
    "[players]",
) { configureHeal() }

/** The shortcut `/heal [players]`. */
fun healCommand() = commandAPICommand("heal") {
    withPermission(CorePermissions.Essentials.HEAL_COMMAND)
    configureHeal()
}

private fun CommandAPICommand.configureHeal() {
    entitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.HEAL_COMMAND_OTHERS)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)
        val self = sender.targetsOnlySelf(players)

        for (player in players) {
            player.runOwned(::heal)

            player.sendText {
                appendSuccessPrefix()
                success(if (self) "Du hast dich geheilt." else "Du wurdest geheilt.")
            }
        }

        sender.sendTargetSummary(players) {
            appendSuccessPrefix()
            targets(players)
            success(" ${players.inflect("wurde", "wurden")} geheilt.")
        }
    }
}

private fun heal(player: Player) {
    player.health = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
    player.fireTicks = 0
    player.foodLevel = 20
}
