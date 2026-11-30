package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction

/** `/surfcore essentials fillstack`: fills the stack in the main hand up to its maximum. */
fun fillStackAction() = PaperAdminAction(
    "fillstack",
    CorePermissions.Essentials.FILLSTACK_COMMAND,
    "Füllt den Stapel in der Hand auf",
) {
    anyExecutor { sender, _ ->
        val player = sender.sourcePlayer()
        val itemInHand = itemInHand(sender)

        itemInHand.amount = itemInHand.maxStackSize

        player.sendText {
            appendSuccessPrefix()
            success("Das Item wurde aufgefüllt.")
        }
    }
}
