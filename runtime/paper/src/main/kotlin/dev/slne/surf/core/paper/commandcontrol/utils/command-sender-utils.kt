package dev.slne.surf.core.paper.commandcontrol.utils

import dev.slne.surf.api.core.util.mutableObjectListOf
import dev.slne.surf.core.core.common.commandcontrol.config.CommandControlConfig
import it.unimi.dsi.fastutil.objects.ObjectList
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender

val CommandSender.allowedCommands: ObjectList<String>
    get() {
        val config = CommandControlConfig.getConfig()
        val allowedCommands = mutableObjectListOf<String>()

        if (config.allowSlashCommands) {
            Bukkit.getCommandMap().knownCommands.keys.forEach { command ->
                if (command.startsWith("/")) {
                    allowedCommands.add(command)
                }
            }
        }

        config.allowedCommands.forEach { (_, allowedCommand) ->
            if (hasPermission(allowedCommand.permission)) {
                allowedCommands.addAll(allowedCommand.commands)
            }
        }

        return allowedCommands.mapTo(mutableObjectListOf(allowedCommands.size)) { it.lowercase() }
    }