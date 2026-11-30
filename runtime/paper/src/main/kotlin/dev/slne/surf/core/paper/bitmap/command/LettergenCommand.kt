package dev.slne.surf.core.paper.bitmap.command

import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.slne.surf.core.paper.bitmap.command.subcommands.headCommand
import dev.slne.surf.core.paper.bitmap.command.subcommands.translateCommand

fun lettergenCommand() = commandAPICommand("lettergen") {
    withPermission(PermissionRegistry.LETTER_GEN_COMMAND)

    translateCommand()
    headCommand()
}