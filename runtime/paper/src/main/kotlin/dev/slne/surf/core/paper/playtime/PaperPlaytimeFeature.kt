package dev.slne.surf.core.paper.playtime

import com.github.shynixn.mccoroutine.folia.scope
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.core.client.playtime.PlaytimeTasks
import dev.slne.surf.core.core.client.playtime.config.PlaytimeConfigManager
import dev.slne.surf.core.paper.PaperPlayerFeature
import dev.slne.surf.core.paper.playtime.command.playtimeAdminActions
import dev.slne.surf.core.paper.playtime.command.playtimeCommand
import dev.slne.surf.core.paper.playtime.listener.PlaytimeListener
import dev.slne.surf.core.paper.plugin

object PaperPlaytimeFeature : PaperPlayerFeature {
    override val name = "playtime"

    override suspend fun onLoad() {
        PlaytimeConfigManager.load(dataPath)
    }

    override suspend fun onEnable() {
        PlaytimeListener.register()
        PlaytimeTasks.start(plugin.scope)

        playtimeCommand()
    }

    override suspend fun onDisable() {
        PlaytimeTasks.stop()
    }

    override fun adminActions() = playtimeAdminActions()
}
