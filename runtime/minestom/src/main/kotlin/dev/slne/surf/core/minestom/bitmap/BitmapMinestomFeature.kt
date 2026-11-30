package dev.slne.surf.core.minestom.bitmap

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.greedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.integerArgument
import dev.slne.surf.api.minestom.command.dsl.stringArgument
import dev.slne.surf.api.minestom.command.dsl.textArgument
import dev.slne.surf.core.core.client.bitmap.BitmapCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend

/**
 * The former surf-bitmap-provider Minestom plugin: `/surfcore bitmap translate|head` (formerly
 * `/lettergen`). The bitmap API itself lives in surf-core-api-common (`dev.slne.surf.core.api.bitmap`).
 */
object BitmapMinestomFeature : MinestomFeature {
    override val id = "bitmap"
    override val switchable = true

    override fun adminActions() = listOf(
        MinestomAdminAction(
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
                BitmapCommands.translate(
                    sender,
                    args.get<String>("foreground"),
                    args.get<String>("shadow"),
                    args.get<String>("background"),
                    args.get<Int>("affix"),
                    args.get<String>("text"),
                )
            }
        },
        MinestomAdminAction(
            "head",
            CorePermissions.Bitmap.ADMIN_HEAD,
            BitmapCommands.HEAD_DESCRIPTION,
            BitmapCommands.HEAD_ARGUMENTS,
        ) {
            stringArgument("player")
            integerArgument("scale", min = 1, optional = true)

            anyExecutorSuspend { sender, args ->
                BitmapCommands.head(sender, args.get<String>("player"), args.getOptional<Int>("scale"))
            }
        },
    )
}
