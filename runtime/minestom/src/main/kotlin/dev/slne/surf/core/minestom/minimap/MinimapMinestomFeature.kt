package dev.slne.surf.core.minestom.minimap

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.minimap.config.CompanionConfigs
import dev.slne.surf.core.core.client.minimap.service.MapSyncService
import dev.slne.surf.core.minestom.minimap.platform.MinestomMinimapPlayer
import net.minestom.server.MinecraftServer
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.SurfCoreMinestomPlugin
import dev.slne.surf.core.minestom.command.minimapAdminActions
import dev.slne.surf.core.minestom.minimap.listener.ChannelAnnounceListener
import dev.slne.surf.core.minestom.minimap.listener.CompanionListener
import net.minestom.server.entity.Player

/**
 * The former surf-minimap-companion Minestom plugin.
 */
object MinimapMinestomFeature : MinestomFeature {
    override val id = "minimap"

    private val log = logger()

    override suspend fun onLoad() {
        CompanionConfigs.init()
        warnIfLevelIdsCollide()
    }

    /**
     * Minestom instances have no world UUID, so a world is identified by its dimension name alone. Without a
     * server ID of its own, this server's worlds get the same level IDs as those of every other Minestom server
     * with the same dimension, and map mods draw their maps into one another. The ID is not derived automatically,
     * since that would move every player's existing maps.
     */
    private fun warnIfLevelIdsCollide() {
        if (CompanionConfigs.current.config.serverId.isNotBlank()) return

        log.atWarning().log(
            "minimap server-id is empty: the level IDs of this server's worlds depend on their dimension name " +
                    "only and collide with every other Minestom server (and instance) using the same dimension. " +
                    "Set one per server: /surfcore config set minimap config.server-id <id> --server <name>"
        )
    }

    override suspend fun onEnable() {
        ChannelAnnounceListener.register(SurfCoreMinestomPlugin.eventNode)
        CompanionListener.register(SurfCoreMinestomPlugin.eventNode)
        // An admin edited the config somewhere in the network.
        CompanionConfigs.onChange { syncOnlinePlayers() }
    }

    /**
     * Syncs every player again after the settings changed, since they can change the level IDs and what each mod
     * enforces.
     */
    fun syncOnlinePlayers() {
        for (player in MinecraftServer.getConnectionManager().onlinePlayers) {
            // The player's instance is only safe to read in their own tick.
            player.scheduler().scheduleNextTick {
                val instance = player.instance ?: return@scheduleNextTick
                MapSyncService.sync(MinestomMinimapPlayer(player, instance))
            }
        }
    }

    override fun adminActions() = minimapAdminActions()

    override fun onPlayerJoin(player: Player) {
        CompanionListener.onJoin(player)
    }

    override fun onPlayerQuit(player: Player) {
        CompanionListener.onQuit(player)
    }
}
