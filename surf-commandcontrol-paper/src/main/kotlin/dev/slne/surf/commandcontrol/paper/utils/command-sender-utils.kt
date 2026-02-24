package dev.slne.surf.commandcontrol.paper.utils

import dev.slne.surf.commandcontrol.core.config.CommandControlConfig.Companion.getConfig
import dev.slne.surf.surfapi.core.api.util.mutableObjectListOf
import dev.slne.surf.surfapi.core.api.util.toObjectList
import it.unimi.dsi.fastutil.objects.ObjectList
import org.bukkit.Bukkit
import org.bukkit.command.CommandSender

val CommandSender.allowedCommands: ObjectList<String> get() {
    val config = getConfig()
    val allowedCommands = mutableObjectListOf<String>()

    if(config.allowSlashCommands) {
        Bukkit.getCommandMap().knownCommands.keys.forEach { command ->
            if(command.startsWith("/")) {
                allowedCommands.add(command)
            }
        }
    }

    val configAllowedCommands = config.allowedCommands

    configAllowedCommands.forEach { allowedCommand ->
        if(hasPermission(allowedCommand.value.permission)) {
            allowedCommands.addAll(allowedCommand.value.commands)
        }
    }

    return allowedCommands.map { it.lowercase() }.toList().toObjectList()
}