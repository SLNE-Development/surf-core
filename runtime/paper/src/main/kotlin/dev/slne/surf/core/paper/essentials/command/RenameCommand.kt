package dev.slne.surf.core.paper.essentials.command

import dev.jorel.commandapi.kotlindsl.commandTree
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration

fun renameCommand() = commandTree("rename") {
    withPermission(CorePermissions.Essentials.RENAME_COMMAND)

    greedyStringArgument("content") {
        playerExecutor { player, arguments ->
            val item = player.inventory.itemInMainHand
            val content: String by arguments

            if (item.isEmpty) {
                player.sendTranslated("essentials.common.no-item-in-hand")
                return@playerExecutor
            }

            if (content.length > 32 && !player.hasPermission(CorePermissions.Essentials.RENAME_COMMAND_BYPASS)) {
                player.sendTranslated("essentials.rename.too-long", "max" to 32)
                return@playerExecutor
            }

            val displayName =
                if (player.hasPermission(CorePermissions.Essentials.RENAME_COMMAND_MINIMESSAGE)) miniMessage.deserialize(
                    content
                ) else Component.text(content)

            item.editMeta {
                it.displayName(displayName.decoration(TextDecoration.ITALIC, false))
            }

            player.sendTranslated("essentials.rename.renamed")
        }
    }
}
