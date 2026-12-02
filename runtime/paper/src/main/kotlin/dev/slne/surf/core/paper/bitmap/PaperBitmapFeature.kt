package dev.slne.surf.core.paper.bitmap

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.integerArgument
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.jorel.commandapi.kotlindsl.textArgument
import dev.slne.surf.core.core.client.bitmap.BitmapCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend

/**
 * The former surf-bitmap-provider Paper plugin: `/surfcore bitmap translate|head` (formerly
 * `/lettergen`). The bitmap API itself lives in surf-core-api-common (`dev.slne.surf.core.api.bitmap`).
 */
object PaperBitmapFeature : PaperFeature {
    override val name = "bitmap"
    override val switchable = true

    override fun adminActions() = listOf(
        PaperAdminAction(
            "translate",
            CorePermissions.Bitmap.ADMIN_TRANSLATE,
            BitmapCommands.TRANSLATE_DESCRIPTION,
            BitmapCommands.TRANSLATE_ARGUMENTS,
        ) {
            textArgument("foreground")
            textArgument("shadow")
            textArgument("background")
            integerArgument("affix")
            greedyStringArgument("text")

            anyExecutor { sender, args ->
                val foreground: String by args
                val shadow: String by args
                val background: String by args
                val affix: Int by args
                val text: String by args

                BitmapCommands.translate(sender, foreground, shadow, background, affix, text)
            }
        },
        PaperAdminAction(
            "head",
            CorePermissions.Bitmap.ADMIN_HEAD,
            BitmapCommands.HEAD_DESCRIPTION,
            BitmapCommands.HEAD_ARGUMENTS,
        ) {
            stringArgument("player")
            integerArgument("scale", min = 1, optional = true)

            anyExecutorSuspend { sender, args ->
                val player: String by args
                val scale: Int? by args

                BitmapCommands.head(sender, player, scale)
            }
        },
    )
}
