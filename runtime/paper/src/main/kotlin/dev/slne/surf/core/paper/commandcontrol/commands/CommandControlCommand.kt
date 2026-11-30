package dev.slne.surf.core.paper.commandcontrol.commands

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.core.common.commandcontrol.config.CommandControlConfig

fun commandControlCommand() = commandAPICommand("commandcontrol") {
    withAliases("commandhide")

    anyExecutor { sender, arguments ->
        CommandControlConfig.reloadFromFile()

        server.onlinePlayers.forEach { onlinePlayer ->
            onlinePlayer.recalculatePermissions()
            onlinePlayer.updateCommands()
        }

        sender.sendText {
            appendSuccessPrefix()
            success("Die CommandControl Konfiguration wurde neu geladen.")
        }
    }
}