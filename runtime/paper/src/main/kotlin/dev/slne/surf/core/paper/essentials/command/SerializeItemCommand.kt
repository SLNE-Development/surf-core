package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import kotlin.io.encoding.Base64
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

/** `/surfcore essentials serializeitem`: the item in the main hand as Base64, to copy. */
fun serializeItemAction() = PaperAdminAction(
    "serializeitem",
    CorePermissions.Essentials.SERIALIZE_ITEM_COMMAND,
    "essentials.admin.help.serializeitem",
) {
    anyExecutor { sender, _ ->
        val player = sender.sourcePlayer()
        val item = itemInHand(sender)
        val bytes = item.serializeAsBytes()
        val base64 = Base64.encode(bytes)

        player.sendTranslated(
            "essentials.serializeitem.serialized",
            "item" to Component.translatable(item.type.translationKey()),
            "bytes" to bytes.size,
            "copy" to player.translate("essentials.serializeitem.copy-button")
                .clickEvent(ClickEvent.copyToClipboard(base64)),
        )
    }
}
