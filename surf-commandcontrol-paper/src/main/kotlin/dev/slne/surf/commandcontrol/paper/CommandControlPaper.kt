@file:Suppress("UnstableApiUsage")
@file:OptIn(NmsUseWithCaution::class)

package dev.slne.surf.commandcontrol.paper

import com.github.shynixn.mccoroutine.folia.SuspendingJavaPlugin
import dev.slne.surf.commandcontrol.core.CommandControlInstance
import dev.slne.surf.commandcontrol.core.config.CommandControlConfig
import dev.slne.surf.commandcontrol.paper.commands.commandControlCommand
import dev.slne.surf.commandcontrol.paper.listeners.CommandListener
import dev.slne.surf.commandcontrol.paper.listeners.CommandSuggestionListener
import dev.slne.surf.surfapi.bukkit.api.event.register
import dev.slne.surf.surfapi.bukkit.api.nms.NmsUseWithCaution
import dev.slne.surf.surfapi.bukkit.api.nms.nmsBridge
import org.bukkit.permissions.Permission
import org.bukkit.plugin.java.JavaPlugin

class CommandControlPaper: SuspendingJavaPlugin() {
    override suspend fun onLoadAsync() {
        CommandControlInstance.onLoad()

        server.pluginManager.addPermissions(CommandControlConfig.allPermissions.map {
            Permission(it)
        })
    }

    override suspend fun onEnableAsync() {
        CommandControlInstance.onEnable()

        commandControlCommand()

        CommandListener.register()
        nmsBridge.registerServerboundPacketListener(CommandSuggestionListener)
    }

    override suspend fun onDisableAsync() {
        CommandControlInstance.onDisable()
    }
}

val plugin = JavaPlugin.getPlugin(CommandControlPaper::class.java)