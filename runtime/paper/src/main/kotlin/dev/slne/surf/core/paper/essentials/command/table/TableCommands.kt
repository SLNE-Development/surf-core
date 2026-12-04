@file:Suppress("DEPRECATION") // Player.openAnvil and the others have no replacement yet.

package dev.slne.surf.core.paper.essentials.command.table

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.entity.Player

/**
 * A command that opens a crafting station for the executing player and confirms it with
 * `essentials.<name>.opened`.
 */
private fun tableCommand(
    name: String,
    permission: String,
    vararg aliases: String,
    open: (Player) -> Unit,
) = commandTree(name) {
    if (aliases.isNotEmpty()) withAliases(*aliases)
    withPermission(permission)
    playerExecutor { player, _ ->
        open(player)
        player.sendTranslated("essentials.$name.opened")
    }
}

fun anvilCommand() = tableCommand("anvil", CorePermissions.Essentials.ANVIL_COMMAND) {
    it.openAnvil(null, true)
}

fun cartographyTableCommand() =
    tableCommand("cartographytable", CorePermissions.Essentials.CARTOGRAPHY_TABLE_COMMAND) {
        it.openCartographyTable(null, true)
    }

fun grindstoneCommand() = tableCommand("grindstone", CorePermissions.Essentials.GRINDSTONE_COMMAND) {
    it.openGrindstone(null, true)
}

fun loomCommand() = tableCommand("loom", CorePermissions.Essentials.LOOM_COMMAND) {
    it.openLoom(null, true)
}

fun smithingTableCommand() = tableCommand("smithingtable", CorePermissions.Essentials.SMITHING_TABLE_COMMAND) {
    it.openSmithingTable(null, true)
}

fun stoneCutterCommand() = tableCommand("stonecutter", CorePermissions.Essentials.STONE_CUTTER_COMMAND) {
    it.openStonecutter(null, true)
}

fun workbenchCommand() = tableCommand("workbench", CorePermissions.Essentials.WORKBENCH_COMMAND, "wb") {
    it.openWorkbench(null, true)
}
