package dev.slne.surf.core.paper.tab

import dev.slne.surf.api.core.event.SurfEventBus
import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import dev.slne.surf.api.paper.event.register
import dev.slne.surf.api.paper.util.getPrefixedName
import dev.slne.surf.core.core.client.tab.config.TablistConfigFile
import dev.slne.surf.core.core.client.tab.hook.ClanHook
import dev.slne.surf.core.core.client.tab.hook.ContentCreatorHook
import dev.slne.surf.core.core.client.tab.hook.FriendsHook
import dev.slne.surf.core.core.client.tab.listener.AfkListener
import dev.slne.surf.core.core.client.tab.redis.TabRedisLoader
import dev.slne.surf.core.core.client.tab.service.TablistService
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.tab.command.tabAdminActions
import dev.slne.surf.core.paper.tab.listener.PlayerListener
import dev.slne.surf.core.paper.tab.listener.VanishListener
import dev.slne.surf.core.paper.tab.platform.PaperTabPlayer
import net.luckperms.api.event.user.UserDataRecalculateEvent
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/**
 * The tab list. It also owns the players' display name (`displayName`, the LuckPerms-prefixed
 * name): set on join and on every LuckPerms recalculation, and rendered as the tab entry's base
 * name.
 */
object PaperTabFeature : PaperFeature {
    override val name = "tab"

    private var displayNameSubscription: AutoCloseable? = null

    override suspend fun onLoad() {
        TablistConfigFile.init()
        TabRedisLoader.register()
    }

    override suspend fun onEnable() {
        TablistService.start()
        // The only LuckPerms subscription of the tab list on Paper: node changes end in a
        // recalculation, and the entry is rendered from the display name this one sets first.
        subscribeToDisplayNameChanges()
        PlayerListener.register()

        SurfEventBus.registerListeners(AfkListener)

        // Clans and content creators are bundled in the same plugin and enabled before tab.
        ClanHook.createListeners()
        ContentCreatorHook.registerListener()
        FriendsHook.createListeners()

        SurfEventBus.registerListeners(VanishListener)
    }

    /**
     * Gives back what this feature subscribed to itself. The Bukkit [PlayerListener] goes with the
     * plugin (Paper unregisters a disabled plugin's listeners); the clan, content creator and
     * friends hooks are in-memory listeners of the shared client that are not removed (also not on
     * Minestom) and do nothing once the tab list is stopped.
     */
    override suspend fun onDisable() {
        SurfEventBus.unregisterListeners(VanishListener)
        SurfEventBus.unregisterListeners(AfkListener)
        displayNameSubscription?.close()
        displayNameSubscription = null
        TablistService.stop()
    }

    override fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = event.player
        updateDisplayName(player)

        // Paper sends the tab list entries (with the server's display names) only after the join
        // event, so names shown now would be overwritten: the joining player would see every name
        // unformatted, in its team colour, until something resent them.
        player.scheduler.run(plugin, { TablistService.viewerJoined(PaperTabPlayer(player)) }, null)
    }

    override fun onPlayerQuit(event: PlayerQuitEvent) {
        TablistService.viewerLeft(event.player.uniqueId)
    }

    override fun adminActions() = tabAdminActions()

    private fun updateDisplayName(player: Player) {
        player.displayName(player.getPrefixedName())
    }

    /**
     * Keeps the display name in step with the LuckPerms prefix, then refreshes the entry once.
     *
     * `NodeAddEvent` and `NodeRemoveEvent` are not subscribed: every node change of a loaded user
     * ends in a `UserDataRecalculateEvent`, and an entry rendered on the node event would still
     * read the old display name (and so the old prefix) before this listener updated it.
     */
    private fun subscribeToDisplayNameChanges() {
        displayNameSubscription = LuckPermsAccess.luckperms.eventBus.subscribe(
            plugin,
            UserDataRecalculateEvent::class.java
        ) { event ->
            val player = Bukkit.getPlayer(event.user.uniqueId) ?: return@subscribe
            player.scheduler.run(plugin, {
                updateDisplayName(player)
                TablistService.updateEntry(player.uniqueId)
            }, null)
        }
    }
}
