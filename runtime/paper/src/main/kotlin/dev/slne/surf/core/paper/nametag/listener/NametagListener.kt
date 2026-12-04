package dev.slne.surf.core.paper.nametag.listener

import dev.slne.surf.core.paper.nametag.platform.nametagLane
import dev.slne.surf.core.core.client.nametag.service.NametagService
import dev.slne.surf.core.paper.nametag.platform.PaperNametagPlayer
import dev.slne.surf.core.paper.plugin
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerHideEntityEvent
import org.bukkit.event.player.PlayerShowEntityEvent

/**
 * Paper's entity hiding: a player hidden from a viewer (vanish, other plugins) loses their nametag
 * for that viewer and gets it back when shown again. Minestom has no such per-viewer hiding
 * events; there the shared service only filters viewers through `NametagPlayer.canSee`. Join and quit are handled by
 * [dev.slne.surf.core.paper.nametag.PaperNametagFeature]'s feature hooks, as on Minestom.
 */
object NametagListener : Listener {
    @EventHandler
    fun onHide(event: PlayerHideEntityEvent) {
        val hiddenPlayer = event.entity as? Player ?: return
        val hidden = PaperNametagPlayer(hiddenPlayer)
        val viewer = PaperNametagPlayer(event.player)

        nametagLane.launch(plugin) {
            NametagService.handleLeave(hidden, viewer)
        }
    }

    @EventHandler
    fun onShow(event: PlayerShowEntityEvent) {
        val shownPlayer = event.entity as? Player ?: return
        val shown = PaperNametagPlayer(shownPlayer)
        val viewer = PaperNametagPlayer(event.player)

        nametagLane.launch(plugin) {
            NametagService.handleJoin(shown, viewer)
        }
    }
}
