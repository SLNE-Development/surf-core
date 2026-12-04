package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import org.bukkit.entity.Player
import org.bukkit.inventory.meta.Damageable

/** `/surfcore essentials repair [players]` */
fun repairAction() = PaperAdminAction(
    "repair",
    CorePermissions.Essentials.REPAIR_COMMAND,
    "essentials.admin.help.repair",
    "[players]",
) {
    visibleEntitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.REPAIR_COMMAND_OTHERS)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)
        val self = sender.targetsOnlySelf(players)

        if (players.size == 1) {
            when (repairProblem(players.single())) {
                RepairProblem.EMPTY_HAND -> sender.failTranslated(
                    if (self) "essentials.common.no-item-in-hand" else "essentials.repair.empty-hand-other"
                )

                RepairProblem.NOT_DAMAGED -> sender.failTranslated(
                    if (self) "essentials.repair.not-damaged-self" else "essentials.repair.not-damaged-other"
                )

                null -> Unit
            }
        }

        val repaired = players.filter { repairProblem(it) == null }
        if (repaired.isEmpty()) {
            sender.failTranslated("essentials.repair.none-damaged")
        }

        for (player in repaired) {
            player.runOwned(::repairItemInHand)

            player.sendTranslated(if (self) "essentials.repair.self" else "essentials.repair.target")
        }

        sender.sendTargetSummary(repaired, "essentials.repair.summary")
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
