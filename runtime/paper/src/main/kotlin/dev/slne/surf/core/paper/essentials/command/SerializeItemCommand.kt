package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import kotlin.io.encoding.Base64
import net.kyori.adventure.text.format.TextDecoration

/** `/surfcore essentials serializeitem`: the item in the main hand as Base64, to copy. */
fun serializeItemAction() = PaperAdminAction(
    "serializeitem",
    CorePermissions.Essentials.SERIALIZE_ITEM_COMMAND,
    "Serialisiert das Item in der Hand als Base64",
) {
    anyExecutor { sender, _ ->
        val player = sender.sourcePlayer()
        val item = itemInHand(sender)
        val bytes = item.serializeAsBytes()
        val base64 = Base64.encode(bytes)

        player.sendText {
            appendSuccessPrefix()
            success("Das Item ")
            translatable(item.type.translationKey())
            success(" wurde in ")
            variableValue(bytes.size)
            success(" Bytes serialisiert und in Base64 kodiert. ")
            append {
                decorate(TextDecoration.ITALIC)
                spacer("kopieren...")
                clickCopiesToClipboard(base64)
            }
        }
    }
}
