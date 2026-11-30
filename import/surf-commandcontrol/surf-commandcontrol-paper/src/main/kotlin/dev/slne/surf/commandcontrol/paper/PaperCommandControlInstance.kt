package dev.slne.surf.commandcontrol.paper

import com.google.auto.service.AutoService
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.SurfPaperNmsBridge
import dev.slne.surf.commandcontrol.core.CommandControlInstance
import dev.slne.surf.commandcontrol.core.config.CommandControlConfig
import dev.slne.surf.commandcontrol.paper.commands.commandControlCommand
import dev.slne.surf.commandcontrol.paper.listeners.CommandListener
import dev.slne.surf.commandcontrol.paper.listeners.CommandSuggestionListener
import org.bukkit.permissions.Permission

@Suppress("UnstableApiUsage")
@OptIn(NmsUseWithCaution::class)
@AutoService(CommandControlInstance::class)
class PaperCommandControlInstance : CommandControlInstance() {
    override val dataPath get() = plugin.dataPath

    override suspend fun onLoad() {
        super.onLoad()

        server.pluginManager.addPermissions(CommandControlConfig.allPermissions.map {
            Permission(it)
        })
    }

    override suspend fun onEnable() {
        super.onEnable()

        commandControlCommand()

        CommandListener.register()
        SurfPaperNmsBridge.registerServerboundPacketListener(CommandSuggestionListener)
    }
}