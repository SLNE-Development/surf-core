package dev.slne.surf.core.paper.essentials

import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.paper.essentials.command.SuicideDeathListener
import dev.slne.surf.core.paper.essentials.listener.*

object PaperListenerManager {
    fun registerAll() {
        AdvancementListener.register()
        FlyCorrectionListener.register()
        GameModeSwitcherCorrectionListener.register()
        TeleportationListener.register()
        UnknownCommandListener.register()
        WorldListener.register()
        SpecialItemListener.register()
        HungerListener.register()
        SuicideDeathListener.register()
    }
}