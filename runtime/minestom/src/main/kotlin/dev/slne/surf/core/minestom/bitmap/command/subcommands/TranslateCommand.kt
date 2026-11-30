package dev.slne.surf.core.minestom.bitmap.command.subcommands

import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.dsl.*
import dev.slne.surf.core.core.common.bitmap.command.sendBitmapTranslation
import dev.slne.surf.core.core.common.bitmap.permission.BitmapPermissions

fun CommandAPICommand.translateCommand() = withSubcommand(
    subcommand("translate") {
        withPermission(BitmapPermissions.LETTER_GEN_COMMAND_TRANSLATE)

        textArgument("foregroundColorInput")
        textArgument("shadowColorInput")
        textArgument("backgroundColorInput")
        integerArgument("affixAmount")
        greedyStringArgument("input")

        anyExecutor { sender, args ->
            val foregroundColorInput: String by args
            val shadowColorInput: String by args
            val backgroundColorInput: String by args
            val affixAmount: Int by args
            val input: String by args

            sender.sendBitmapTranslation(
                foregroundColorInput,
                shadowColorInput,
                backgroundColorInput,
                affixAmount,
                input
            )
        }
    }
)
