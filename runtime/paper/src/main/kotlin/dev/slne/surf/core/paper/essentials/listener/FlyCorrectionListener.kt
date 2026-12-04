package dev.slne.surf.core.paper.essentials.listener

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import dev.slne.surf.core.paper.essentials.service.allowsFlight
import dev.slne.surf.core.paper.essentials.service.flyService
import dev.slne.surf.core.paper.plugin
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/**
 * Keeps the flight ability across the moments the game resets it (join, respawn, game mode and
 * world change). The one source of truth for `/fly` is the stored state ([flyService]); a flight
 * ability granted otherwise is remembered while the player is in creative or spectator mode and
 * given back when they leave it.
 *
 * Everything runs on the player's own thread: the events fire there, and the follow-up one tick
 * later goes through the player's scheduler (which drops it when the player left).
 */
object FlyCorrectionListener : Listener {
    /** Flight state from before creative/spectator mode, for players without a stored `/fly`. */
    private val remembered = ConcurrentHashMap<UUID, FlightState>()

    private data class FlightState(val allowFlight: Boolean, val flying: Boolean)

    @EventHandler
    fun onPlayerJoin(event: PlayerJoinEvent) {
        flyService.updateFlying(event.player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlayerGameModeChange(event: PlayerGameModeChangeEvent) {
        val player = event.player
        val wasFlightMode = player.gameMode.allowsFlight()
        val isFlightMode = event.newGameMode.allowsFlight()

        if (!wasFlightMode && isFlightMode) {
            if (player.allowFlight) {
                remembered[player.uniqueId] = FlightState(allowFlight = true, flying = player.isFlying)
            }
            return
        }

        val previous = if (wasFlightMode && !isFlightMode) remembered.remove(player.uniqueId) else null

        // The event fires before the game mode (and with it the flight ability) changes.
        nextTick(player) {
            if (flyService.isFlyingSaved(it)) {
                flyService.updateFlying(it)
            } else if (previous != null && !it.gameMode.allowsFlight()) {
                it.allowFlight = previous.allowFlight
                it.isFlying = previous.flying && previous.allowFlight
            }
        }
    }

    @EventHandler
    fun onPlayerRespawn(event: PlayerPostRespawnEvent) {
        flyService.updateFlying(event.player)
    }

    @EventHandler
    fun onPlayerChangedWorld(event: PlayerChangedWorldEvent) {
        nextTick(event.player, flyService::updateFlying)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        remembered.remove(event.player.uniqueId)
    }

    private fun nextTick(player: Player, block: (Player) -> Unit) {
        player.scheduler.runDelayed(plugin, { block(player) }, null, 1L)
    }
}
