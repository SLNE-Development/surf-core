package dev.slne.surf.core.paper.tab.platform

import dev.slne.surf.core.paper.coroutine.FeatureLane
import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.tab.platform.TabPlatform
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.tab.PaperTabFeature
import dev.slne.surf.core.paper.vanish.service.VanishService
import java.util.*
import kotlinx.coroutines.CoroutineScope
import org.bukkit.Bukkit

@AutoService(TabPlatform::class)
class PaperTabPlatform : TabPlatform {
    override val dataPath get() = PaperTabFeature.dataPath

    override fun onlinePlayers() = Bukkit.getOnlinePlayers().map { PaperTabPlayer(it) }

    override fun onlinePlayerCount() = Bukkit.getOnlinePlayers().size

    override fun player(playerUuid: UUID) = Bukkit.getPlayer(playerUuid)?.let { PaperTabPlayer(it) }

    override fun maxPlayerCount() = Bukkit.getMaxPlayers()

    override fun isVanished(playerUuid: UUID) = VanishService.isVanished(playerUuid)

    /** The tab list renders on a lane of its own, in order, without waiting for other features. */
    override fun launch(block: suspend CoroutineScope.() -> Unit) = lane.launch(plugin, block)

    private companion object {
        val lane = FeatureLane()
    }
}
