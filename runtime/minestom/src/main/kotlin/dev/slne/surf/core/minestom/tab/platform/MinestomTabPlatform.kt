package dev.slne.surf.core.minestom.tab.platform

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.coroutine.minestomScope
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.tab.platform.TabPlatform
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.core.minestom.tab.TabMinestomFeature
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import dev.slne.surf.core.api.SurfCoreApi

@AutoService(TabPlatform::class)
class MinestomTabPlatform : TabPlatform {
    override val dataPath get() = TabMinestomFeature.dataDirectory

    override fun onlinePlayers() = ConnectionManager.onlinePlayers.map { MinestomTabPlayer(it) }

    override fun onlinePlayerCount() = ConnectionManager.onlinePlayers.size

    override fun player(playerUuid: UUID) =
        ConnectionManager.getOnlinePlayerByUuid(playerUuid)?.let { MinestomTabPlayer(it) }

    override fun maxPlayerCount() = SurfCoreApi.currentServer().maxPlayers

    override fun isVanished(playerUuid: UUID) = VanishedPlayers.isVanished(playerUuid)

    override fun launch(block: suspend CoroutineScope.() -> Unit) = minestomScope.launch(block = block)
}
