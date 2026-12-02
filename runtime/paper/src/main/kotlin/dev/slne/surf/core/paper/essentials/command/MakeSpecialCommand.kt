package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.essentials.service.specialItemService

/** `/surfcore essentials makespecial`: marks the item in the main hand as a special item. */
fun makeSpecialAction() = PaperAdminAction(
    "makespecial",
    CorePermissions.Essentials.MAKE_SPECIAL_COMMAND,
    "essentials.admin.help.makespecial",
) {
    anyExecutor { sender, _ ->
        val player = sender.sourcePlayer()
        val itemInHand = itemInHand(sender)

        specialItemService.makeSpecial(itemInHand)
        specialItemService.unMarkAsAnnounced(itemInHand)

        player.sendTranslated("essentials.makespecial.marked")
    }
}
