package dev.slne.surf.core.minestom.bitmap.command

import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.core.core.common.bitmap.permission.BitmapPermissions
import dev.slne.surf.core.minestom.bitmap.command.subcommands.headCommand
import dev.slne.surf.core.minestom.bitmap.command.subcommands.translateCommand

fun lettergenCommand() = commandAPICommand("lettergen") {
    withPermission(BitmapPermissions.LETTER_GEN_COMMAND)

    translateCommand()
    headCommand()
}
