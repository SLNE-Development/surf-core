package dev.slne.surf.core.paper.essentials.listener

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerJoinEvent

/**
 * Lets players with [CorePermissions.Essentials.GAME_MODE_SWITCHER] use the F3+F4 game mode switcher
 * and limits it to the game modes they hold the node for.
 *
 * Since Minecraft 1.21.6 the client opens the switcher only with operator level 2 or more, so the
 * listener sends that level to such players on join, world change and respawn. A Paper change to
 * allow the switcher without it is pending.
 *
 * @see [Paper Issue #13489](https://github.com/PaperMC/Paper/issues/13489)
 * @see [Paper PR #13507](https://github.com/PaperMC/Paper/pull/13507)
 */
object GameModeSwitcherCorrectionListener : Listener {
    @EventHandler
    fun onGameModeChange(event: PlayerGameModeChangeEvent) {
        if (event.cause != PlayerGameModeChangeEvent.Cause.GAMEMODE_SWITCHER) {
            return
        }

        if (!event.player.hasPermission(CorePermissions.Essentials.gameMode(event.newGameMode.name))) {
            event.player.sendTranslated(
                "essentials.listener.gamemode-switch-denied",
                "gamemode" to Component.translatable(event.newGameMode.translationKey()),
            )
            event.isCancelled = true
            return
        }

        event.player.sendTranslated(
            "essentials.listener.gamemode-switched",
            "gamemode" to Component.translatable(event.newGameMode.translationKey()),
        )
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        if (event.player.hasPermission(CorePermissions.Essentials.GAME_MODE_SWITCHER)) {
            fixGameModeSwitcher(event.player)
        }
    }

    @EventHandler
    fun onWorldChange(event: PlayerChangedWorldEvent) {
        if (event.player.hasPermission(CorePermissions.Essentials.GAME_MODE_SWITCHER)) {
            fixGameModeSwitcher(event.player)
        }
    }

    @EventHandler
    fun afterRespawn(event: PlayerPostRespawnEvent) {
        if (event.player.hasPermission(CorePermissions.Essentials.GAME_MODE_SWITCHER)) {
            fixGameModeSwitcher(event.player)
        }
    }

    private fun fixGameModeSwitcher(player: Player) {
        player.sendOpLevel(2.toByte())
    }
}