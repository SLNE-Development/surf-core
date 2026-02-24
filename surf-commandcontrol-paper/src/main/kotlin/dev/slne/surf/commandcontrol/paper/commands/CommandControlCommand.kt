package dev.slne.surf.commandcontrol.paper.commands

import dev.jorel.commandapi.CommandAPI
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.slne.surf.commandcontrol.core.config.CommandControlConfig
import dev.slne.surf.surfapi.bukkit.api.extensions.server
import dev.slne.surf.surfapi.core.api.messages.adventure.sendText

fun commandControlCommand() = commandAPICommand("commandcontrol") {
    withAliases("commandhide")

    anyExecutor { sender, arguments ->
        CommandControlConfig.reloadFromFile()

        server.onlinePlayers.forEach {onlinePlayer ->
            onlinePlayer.recalculatePermissions()
            CommandAPI.updateRequirements(onlinePlayer)
        }

        sender.sendText {
            appendSuccessPrefix()
            success("Die CommandControl Konfiguration wurde neu geladen.")
        }
    }
}