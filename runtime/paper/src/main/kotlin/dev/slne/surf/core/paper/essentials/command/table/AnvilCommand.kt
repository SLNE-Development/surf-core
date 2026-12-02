@file:Suppress("DEPRECATION")

package dev.slne.surf.core.paper.essentials.command.table

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions

fun anvilCommand() = commandTree("anvil") {
    withPermission(CorePermissions.Essentials.ANVIL_COMMAND)
    playerExecutor { player, _ ->
        player.openAnvil(null, true)
        player.sendTranslated("essentials.anvil.opened")
    }
}
