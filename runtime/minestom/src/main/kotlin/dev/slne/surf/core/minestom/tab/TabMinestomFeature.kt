package dev.slne.surf.core.minestom.tab

import dev.slne.surf.api.core.event.SurfEventBus
import dev.slne.surf.core.core.client.tab.config.TablistConfigFile
import dev.slne.surf.core.core.client.tab.hook.ClanHook
import dev.slne.surf.core.core.client.tab.hook.ContentCreatorHook
import dev.slne.surf.core.core.client.tab.hook.FriendsHook
import dev.slne.surf.core.core.client.tab.hook.LuckPermsHook
import dev.slne.surf.core.core.client.tab.listener.AfkListener
import dev.slne.surf.core.core.client.tab.listener.TabLanguageListener
import dev.slne.surf.core.core.client.tab.redis.TabRedisLoader
import dev.slne.surf.core.core.client.tab.service.TablistService
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.hook.subscribeToLuckPermsUserChanges
import dev.slne.surf.core.minestom.tab.command.tabAdminActions
import dev.slne.surf.core.minestom.tab.platform.MinestomTabPlayer
import net.minestom.server.entity.Player

object TabMinestomFeature : MinestomFeature {
    override val id = "tab"

    private var luckPermsSubscription: AutoCloseable? = null

    override suspend fun onLoad() {
        TablistConfigFile.init()
        TabRedisLoader.register()

        TablistService.start()

        luckPermsSubscription = subscribeToLuckPermsUserChanges(LuckPermsHook::updatePlayerInTablist)
        ClanHook.createListeners()
        ContentCreatorHook.registerListener()
        FriendsHook.createListeners()
    }

    override suspend fun onEnable() {
        SurfEventBus.registerListeners(AfkListener)
        SurfEventBus.registerListeners(TabLanguageListener)
    }

    override fun adminActions() = tabAdminActions()

    override suspend fun onDisable() {
        SurfEventBus.unregisterListeners(TabLanguageListener)
        SurfEventBus.unregisterListeners(AfkListener)
        luckPermsSubscription?.close()
        luckPermsSubscription = null
        TablistService.stop()
    }

    override fun onPlayerJoin(player: Player) {
        TablistService.viewerJoined(MinestomTabPlayer(player))
    }

    override fun onPlayerQuit(player: Player) {
        TablistService.viewerLeft(player.uuid)
    }
}
