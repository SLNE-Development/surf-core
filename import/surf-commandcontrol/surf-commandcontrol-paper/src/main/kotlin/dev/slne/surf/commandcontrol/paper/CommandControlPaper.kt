package dev.slne.surf.commandcontrol.paper

import com.github.shynixn.mccoroutine.folia.SuspendingJavaPlugin
import dev.slne.surf.commandcontrol.core.CommandControlInstance
import org.bukkit.plugin.java.JavaPlugin

class CommandControlPaper : SuspendingJavaPlugin() {
    override suspend fun onLoadAsync() {
        CommandControlInstance.get().onLoad()
    }

    override suspend fun onEnableAsync() {
        CommandControlInstance.get().onEnable()
    }

    override suspend fun onDisableAsync() {
        CommandControlInstance.get().onDisable()
    }
}

val plugin = JavaPlugin.getPlugin(CommandControlPaper::class.java)