package dev.slne.surf.core.paper.playtime.platform

import dev.slne.surf.core.paper.coroutine.launchIo
import com.github.shynixn.mccoroutine.folia.entityDispatcher
import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import com.google.auto.service.AutoService
import dev.slne.surf.core.api.playtime.event.AfkStateChangeEvent
import dev.slne.surf.core.core.client.playtime.platform.PlaytimePlatform
import dev.slne.surf.core.paper.plugin
import java.util.*
import kotlinx.coroutines.CoroutineScope
import org.bukkit.Bukkit

@AutoService(PlaytimePlatform::class)
class PaperPlaytimePlatform : PlaytimePlatform {

    override fun onlinePlayer(playerUuid: UUID) = Bukkit.getPlayer(playerUuid)

    override fun launchAsync(block: suspend CoroutineScope.() -> Unit) = plugin.launchIo(block)

    override fun runForPlayer(playerUuid: UUID, block: () -> Unit) {
        val player = Bukkit.getPlayer(playerUuid) ?: return

        plugin.launch(plugin.entityDispatcher(player)) {
            if (player.isOnline) {
                block()
            }
        }
    }

    override fun callAfkStateChangeEvent(event: AfkStateChangeEvent) {
        plugin.launch(plugin.globalRegionDispatcher) {
            event.call()
        }
    }
}
