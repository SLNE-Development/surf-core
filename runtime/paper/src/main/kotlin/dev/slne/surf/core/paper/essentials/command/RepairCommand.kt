package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.failCommand
import org.bukkit.entity.Player
import org.bukkit.inventory.meta.Damageable

/** `/surfcore essentials repair [players]` */
fun repairAction() = PaperAdminAction(
    "repair",
    CorePermissions.Essentials.REPAIR_COMMAND,
    "Repariert das Item in der Hand",
    "[players]",
) {
    entitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.REPAIR_COMMAND_OTHERS)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)
        val self = sender.targetsOnlySelf(players)

        if (players.size == 1) {
            when (repairProblem(players.single())) {
                RepairProblem.EMPTY_HAND -> failCommand(
                    if (self) "Du musst ein Item in der Hand halten." else "Der Spieler muss ein Item in der Hand halten."
                )

                RepairProblem.NOT_DAMAGED -> failCommand(
                    if (self) "Das Item in deiner Hand ist nicht beschädigt."
                    else "Das Item in der Hand des Spielers ist nicht beschädigt."
                )

                null -> Unit
            }
        }

        val repaired = players.filter { repairProblem(it) == null }
        if (repaired.isEmpty()) {
            failCommand("Keiner der Spieler hält ein beschädigtes Item in der Hand.")
        }

        for (player in repaired) {
            player.runOwned(::repairItemInHand)

            player.sendText {
                appendSuccessPrefix()
                success(if (self) "Das Item wurde repariert." else "Dein Item wurde repariert.")
            }
        }

        sender.sendTargetSummary(repaired) {
            appendSuccessPrefix()
            success("Das Item von ")
            targets(repaired)
            success(" wurde repariert.")
        }
    }
}

private enum class RepairProblem { EMPTY_HAND, NOT_DAMAGED }

private fun repairProblem(player: Player): RepairProblem? {
    val item = player.inventory.itemInMainHand
    if (item.isEmpty) return RepairProblem.EMPTY_HAND

    val meta = item.itemMeta as? Damageable
    return if (meta != null && meta.hasDamage()) null else RepairProblem.NOT_DAMAGED
}

private fun repairItemInHand(player: Player) {
    player.inventory.itemInMainHand.editMeta(Damageable::class.java) { it.damage = 0 }
}
