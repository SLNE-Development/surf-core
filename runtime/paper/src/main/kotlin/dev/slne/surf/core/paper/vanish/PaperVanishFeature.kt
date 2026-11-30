package dev.slne.surf.core.paper.vanish

import com.github.retrooper.packetevents.PacketEvents
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.vanish.command.vanishAdminActions
import dev.slne.surf.core.paper.vanish.command.vanishCommand
import dev.slne.surf.core.paper.vanish.config.initVanishConfig
import dev.slne.surf.core.paper.vanish.listener.*
import dev.slne.surf.core.paper.vanish.service.VanishService

/**
 * The former surf-vanish Paper plugin.
 */
object PaperVanishFeature : PaperFeature {
    override val name = "vanish"

    override suspend fun onLoad() {
        initVanishConfig(dataPath)
        VanishService.registerRedis()
    }

    override suspend fun onEnable() {
        ConnectionListener.register()
        SilencePlayerListener.register()
        AdvancementListener.register()
        GameModeChangeListener.register()
        TabCompleteListener.register()
        PacketEvents.getAPI().eventManager.registerListener(HotkeyListener)

        vanishCommand()

        VanishService.startActionbarTask()
    }

    override suspend fun onDisable() {
        VanishService.stopActionbarTask()
        PacketEvents.getAPI().eventManager.unregisterListener(HotkeyListener)
    }

    override fun adminActions() = vanishAdminActions()
}
