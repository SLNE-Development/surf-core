package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction

/** `/surfcore essentials fillstack`: fills the stack in the main hand up to its maximum. */
fun fillStackAction() = PaperAdminAction(
    "fillstack",
    CorePermissions.Essentials.FILLSTACK_COMMAND,
    "essentials.admin.help.fillstack",
) {
    anyExecutor { sender, _ ->
        val player = sender.sourcePlayer()
        val itemInHand = itemInHand(sender)

        itemInHand.amount = itemInHand.maxStackSize

        player.sendTranslated("essentials.fillstack.filled")
    }
}
