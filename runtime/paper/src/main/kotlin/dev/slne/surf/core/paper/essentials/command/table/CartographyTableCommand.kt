@file:Suppress("DEPRECATION")

package dev.slne.surf.core.paper.essentials.command.table

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions

fun cartographyTableCommand() = commandTree("cartographytable") {
    withPermission(CorePermissions.Essentials.CARTOGRAPHY_TABLE_COMMAND)
    playerExecutor { player, _ ->
        player.openCartographyTable(null, true)
        player.sendTranslated("essentials.cartographytable.opened")
    }
}
