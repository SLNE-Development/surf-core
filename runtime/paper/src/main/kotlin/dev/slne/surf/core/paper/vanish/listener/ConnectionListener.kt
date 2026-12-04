package dev.slne.surf.core.paper.vanish.listener

import dev.slne.surf.core.paper.vanish.service.vanishLane
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.api.paper.glow.SurfGlowingApi
import dev.slne.surf.api.paper.util.forEachPlayerInRegion
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.vanish.service.VANISH_GLOW_COLOR
import dev.slne.surf.core.paper.vanish.service.VanishService
import dev.slne.surf.core.paper.vanish.util.canVanishSee
import dev.slne.surf.core.paper.vanish.util.isVanished
import io.papermc.paper.event.player.PlayerClientLoadedWorldEvent
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.Bukkit
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

object ConnectionListener : Listener {
    private val pendingFlyRestore = ConcurrentHashMap.newKeySet<UUID>()

    /**
     * Applies the vanish rule in both directions inside the join event: right after it the server
     * sends the tab list entries (of the joining player to everybody who can see them, and of
     * everybody the joining player can see to them) and starts tracking the entities, so a hide
     * scheduled for later would show a vanished player for at least a tick.
     *
     * The joining player is hidden from vanished players they may not see, and a vanished joining
     * player from everybody who may not see them. On Folia only the players of the joining player's
     * region can be changed here; [onConnect] hides the joining player from the others on their own
     * regions.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    fun hideOnJoin(event: PlayerJoinEvent) {
        val player = event.player
        // Drops a vanish the player may no longer hold before anybody is hidden from them.
        val vanished = VanishService.restoreOnJoin(player)

        VanishService.allOnline().forEach { vanishedPlayer ->
            if (!player.canVanishSee(vanishedPlayer)) {
                player.hidePlayer(plugin, vanishedPlayer)
            }
        }

        if (!vanished) return

        // Permission changes since the vanish count from here on, for this hide as well.
        VanishService.refreshPriority(player)
        VanishService.applyWorldState(player, vanished = true)

        for (onlinePlayer in Bukkit.getOnlinePlayers()) {
            if (onlinePlayer.uniqueId == player.uniqueId || !Bukkit.isOwnedByCurrentRegion(onlinePlayer)) continue

            if (!onlinePlayer.canVanishSee(player)) {
                onlinePlayer.hidePlayer(plugin, player)
            }
        }
    }

    @EventHandler
    fun onConnect(event: PlayerJoinEvent) {
        val player = event.player

        pendingFlyRestore.add(player.uniqueId)

        if (player.isVanished) {
            event.joinMessage(null)

            if (VanishService.isSpectating(player.uniqueId)) {
                VanishService.createAndShowScoreboard(player)
            }

            VanishService.current(player)?.player?.let { currentPlayer ->
                SurfGlowingApi.makeGlowing(currentPlayer, player, VANISH_GLOW_COLOR)
            }

            vanishLane.launch(plugin) {
                forEachPlayerInRegion(plugin, { onlinePlayer ->
                    if (onlinePlayer.uniqueId == player.uniqueId) {
                        return@forEachPlayerInRegion
                    }

                    // Only players who may see vanished players learn about the vanished join.
                    if (!onlinePlayer.canVanishSee(player)) {
                        // Hidden in hideOnJoin already, except on Folia in other regions.
                        if (onlinePlayer.canSee(player)) {
                            onlinePlayer.hidePlayer(plugin, player)
                        }
                    } else {
                        onlinePlayer.sendTranslated("vanish.notify.joined", "player" to player.name)
                    }
                }, true)
            }

            player.sendTranslated("vanish.notify.still-vanished")
        }
    }

    @EventHandler
    fun onClientLoaded(event: PlayerClientLoadedWorldEvent) {
        val player = event.player

        if (!pendingFlyRestore.remove(player.uniqueId)) {
            return
        }

        if (player.hasPermission(CorePermissions.Vanish.VANISH_SAVE_FLY_STATE)) {
            if (VanishService.getFlyState(player.uniqueId)) {
                player.allowFlight = true
                player.isFlying = true
            }
        }
    }

    @EventHandler
    fun onDisconnect(event: PlayerQuitEvent) {
        val player = event.player

        pendingFlyRestore.remove(player.uniqueId)
        HotkeyListener.forget(player.uniqueId)
        VanishService.hideAndDeleteScoreboard(player)

        // Only players whose fly state is restored keep one; everybody else would add an entry per
        // player that never goes away.
        if (player.hasPermission(CorePermissions.Vanish.VANISH_SAVE_FLY_STATE)) {
            VanishService.setFlyState(player.uniqueId, player.isFlying)
        } else {
            VanishService.forgetFlyState(player.uniqueId)
        }

        if (player.isVanished) {
            event.quitMessage(null)

            Bukkit.getOnlinePlayers()
                .filterNot { it.uniqueId == player.uniqueId }
                .forEach { onlinePlayer ->
                    if (onlinePlayer.canVanishSee(player)) {
                        onlinePlayer.sendTranslated("vanish.notify.left", "player" to player.name)
                    }
                }
        }
    }
}