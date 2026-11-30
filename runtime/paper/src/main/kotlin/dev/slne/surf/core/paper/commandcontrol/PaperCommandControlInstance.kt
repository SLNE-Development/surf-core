package dev.slne.surf.core.paper.commandcontrol

import com.google.auto.service.AutoService
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.api.paper.nms.NmsUseWithCaution
import dev.slne.surf.api.paper.nms.SurfPaperNmsBridge
import dev.slne.surf.core.core.common.commandcontrol.CommandControlInstance
import dev.slne.surf.core.core.common.commandcontrol.config.CommandControlConfig
import dev.slne.surf.core.paper.commandcontrol.commands.commandControlCommand
import dev.slne.surf.core.paper.commandcontrol.listeners.CommandListener
import dev.slne.surf.core.paper.commandcontrol.listeners.CommandSuggestionListener
import org.bukkit.permissions.Permission

@Suppress("UnstableApiUsage")
@OptIn(NmsUseWithCaution::class)
@AutoService(CommandControlInstance::class)
class PaperCommandControlInstance : CommandControlInstance() {
    override val dataPath get() = PaperCommandControlFeature.dataPath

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