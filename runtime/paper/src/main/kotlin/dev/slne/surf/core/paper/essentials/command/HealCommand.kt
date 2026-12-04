package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player

/** `/surfcore essentials heal [players]` */
fun healAction() = PaperAdminAction(
    "heal",
    CorePermissions.Essentials.HEAL_COMMAND,
    "essentials.admin.help.heal",
    "[players]",
) { configureHeal() }

/** The shortcut `/heal [players]`. */
fun healCommand() = commandAPICommand("heal") {
    withPermission(CorePermissions.Essentials.HEAL_COMMAND)
    configureHeal()
}

private fun CommandAPICommand.configureHeal() {
    visibleEntitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.HEAL_COMMAND_OTHERS)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)
        val self = sender.targetsOnlySelf(players)

        for (player in players) {
            player.runOwned(::heal)

            player.sendTranslated(if (self) "essentials.heal.self" else "essentials.heal.target")
        }

        sender.sendTargetSummary(players, "essentials.heal.summary")
    }
}

private fun heal(player: Player) {
    player.health = player.getAttribute(Attribute.MAX_HEALTH)?.value ?: 20.0
    player.fireTicks = 0
    player.foodLevel = 20
}
