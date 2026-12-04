package dev.slne.surf.core.paper.essentials.service

import org.bukkit.GameMode
import org.bukkit.entity.Player

/**
 * The game mode a player had before `/spectate <target>` made them a spectator. It is given back
 * when they stop spectating, and on their next join if they left while spectating, so the command
 * never leaves a lasting spectator mode behind. Call everything on the player's thread.
 */
object SpectateService {
    private val group = EssentialsKeys.SPECTATE
    private val key = EssentialsKeys.SPECTATE_PREVIOUS_GAME_MODE

    /**
     * Switches [player] to spectator mode, remembering the mode they have. A player already in
     * spectator mode (the next target) keeps the mode remembered before; one in another mode
     * replaces it, as a remembered mode is stale once their mode was changed since.
     */
    fun enterSpectator(player: Player) {
        val pdc = player.persistentDataContainer
        if (player.gameMode != GameMode.SPECTATOR) {
            group.set(pdc, key, player.gameMode.name)
        }
        player.gameMode = GameMode.SPECTATOR
    }

    fun isSpectating(player: Player): Boolean = group.get(player.persistentDataContainer, key) != null

    /** Gives [player] the game mode they had before spectating; does nothing when none is remembered. */
    fun restore(player: Player) {
        val pdc = player.persistentDataContainer
        val previous = group.get(pdc, key) ?: return
        group.remove(pdc, key)
        val mode = GameMode.entries.firstOrNull { it.name == previous } ?: return
        if (player.gameMode == GameMode.SPECTATOR) player.gameMode = mode
    }
}
