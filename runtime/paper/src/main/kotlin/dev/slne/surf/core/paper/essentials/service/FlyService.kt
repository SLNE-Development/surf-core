package dev.slne.surf.core.paper.essentials.service

import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.GameMode
import org.bukkit.entity.Player

class FlyService {
    /**
     * Flight granted otherwise than by `/fly` (another plugin, for example), remembered while the
     * player is in creative or spectator mode for players without a stored `/fly`. A `/fly` choice
     * made in that time replaces it, see [setFlying].
     */
    private val remembered = ConcurrentHashMap<UUID, FlightState>()

    /** A flight ability remembered by [enteredFlightMode]. */
    data class FlightState(val allowFlight: Boolean, val flying: Boolean)

    /**
     * Switches the `/fly` state of [player]. In creative and spectator mode the game mode itself
     * decides about flight, so only the stored state changes there.
     */
    fun setFlying(player: Player, flying: Boolean, save: Boolean) {
        if (flying || !player.gameMode.allowsFlight()) {
            player.allowFlight = flying
            player.isFlying = flying
        }

        if (save) {
            EssentialsKeys.FLY.set(player.persistentDataContainer, EssentialsKeys.FLYING, flying)
            // The stored choice decides from now on, also once creative/spectator mode ends.
            remembered.remove(player.uniqueId)
        }
    }

    fun canFly(player: Player) = player.allowFlight

    /** Whether `/fly` is on for [player]: the stored state in creative/spectator, else the flight ability. */
    fun isFlyEnabled(player: Player): Boolean =
        if (player.gameMode.allowsFlight()) isFlyingSaved(player) else player.allowFlight

    /** Whether `/fly` was switched on for [player] and is stored on the player. */
    fun isFlyingSaved(player: Player): Boolean =
        EssentialsKeys.FLY.get(player.persistentDataContainer, EssentialsKeys.FLYING) ?: false

    /**
     * Restores the stored `/fly` state after the game reset the flight ability (join, respawn,
     * game mode or world change). A player who lost [CorePermissions.Essentials.FLY_COMMAND] loses
     * the stored state and the flight it granted instead. Call on the player's thread.
     */
    fun updateFlying(player: Player) {
        if (!isFlyingSaved(player)) return

        if (player.hasPermission(CorePermissions.Essentials.FLY_COMMAND)) {
            setFlying(player, flying = true, save = false)
        } else {
            setFlying(player, flying = false, save = true)
        }
    }

    /**
     * Call when [player] enters creative or spectator mode (before the game mode changes): keeps
     * a flight ability that does not come from a stored `/fly` for [leftFlightMode].
     */
    fun enteredFlightMode(player: Player) {
        if (player.allowFlight && !isFlyingSaved(player)) {
            remembered[player.uniqueId] = FlightState(allowFlight = true, flying = player.isFlying)
        } else {
            remembered.remove(player.uniqueId)
        }
    }

    /**
     * Call one tick after [player] left creative or spectator mode, with the result of
     * [takeRemembered] taken when the event fired: restores the stored `/fly`, or else the flight
     * ability remembered on [enteredFlightMode].
     */
    fun leftFlightMode(player: Player, remembered: FlightState?) {
        if (isFlyingSaved(player)) {
            updateFlying(player)
        } else if (remembered != null && !player.gameMode.allowsFlight()) {
            player.allowFlight = remembered.allowFlight
            player.isFlying = remembered.flying && remembered.allowFlight
        }
    }

    /** Removes and returns what [enteredFlightMode] remembered for [player]. */
    fun takeRemembered(player: Player): FlightState? = remembered.remove(player.uniqueId)

    fun forget(uuid: UUID) {
        remembered.remove(uuid)
    }

    companion object {
        val INSTANCE = FlyService()
    }
}

/** Creative and spectator mode grant flight themselves. */
fun GameMode.allowsFlight() = this == GameMode.CREATIVE || this == GameMode.SPECTATOR

val flyService get() = FlyService.INSTANCE
