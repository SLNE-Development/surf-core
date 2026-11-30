package dev.slne.surf.core.minestom.minimap

import dev.slne.surf.core.core.client.minimap.config.CompanionConfigs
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

    override suspend fun onLoad() {
        CompanionConfigs.init()
    }

    override suspend fun onEnable() {
        ChannelAnnounceListener.register(SurfCoreMinestomPlugin.eventNode)
        CompanionListener.register(SurfCoreMinestomPlugin.eventNode)
    }

    override fun adminActions() = minimapAdminActions()

    override fun onPlayerJoin(player: Player) {
        CompanionListener.onJoin(player)
    }

    override fun onPlayerQuit(player: Player) {
        CompanionListener.onQuit(player)
    }
}
