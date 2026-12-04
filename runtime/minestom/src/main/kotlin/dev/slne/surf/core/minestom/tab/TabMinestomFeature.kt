package dev.slne.surf.core.minestom.tab

import dev.slne.surf.api.core.event.SurfEventBus
import dev.slne.surf.core.core.client.tab.config.TablistConfigFile
import dev.slne.surf.core.core.client.tab.hook.ClanHook
import dev.slne.surf.core.core.client.tab.hook.ContentCreatorHook
import dev.slne.surf.core.core.client.tab.hook.FriendsHook
import dev.slne.surf.core.core.client.tab.hook.LuckPermsHook
import dev.slne.surf.core.core.client.tab.listener.AfkListener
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

    /** Only what must exist before Redis is frozen, as on Paper. */
    override suspend fun onLoad() {
        TablistConfigFile.init()
        TabRedisLoader.register()
    }

    /**
     * Starts rendering once Redis is connected, as on Paper (it used to start in [onLoad], before
     * the network state its placeholders read was available).
     */
    override suspend fun onEnable() {
        TablistService.start()

        luckPermsSubscription = subscribeToLuckPermsUserChanges(LuckPermsHook::updatePlayerInTablist)
        SurfEventBus.registerListeners(AfkListener)

        // Clans and content creators are bundled in the same plugin and enabled before tab.
        ClanHook.createListeners()
        ContentCreatorHook.registerListener()
        FriendsHook.createListeners()
    }

    override fun adminActions() = tabAdminActions()

    override suspend fun onDisable() {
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
