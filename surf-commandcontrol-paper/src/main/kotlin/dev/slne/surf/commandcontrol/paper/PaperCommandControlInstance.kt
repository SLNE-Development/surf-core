package dev.slne.surf.commandcontrol.paper

import com.google.auto.service.AutoService
import dev.slne.surf.commandcontrol.core.CommandControlInstance
import net.kyori.adventure.util.Services

@AutoService(CommandControlInstance::class)
class PaperCommandControlInstance: CommandControlInstance, Services.Fallback {
    override val pluginDataPath = plugin.dataPath

    override suspend fun onLoad() {

    }

    override suspend fun onEnable() {

    }

    override suspend fun onDisable() {
        
    }
}