package dev.slne.surf.core.paper.chat.listener

import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent
import dev.slne.surf.api.paper.event.common.connection.PlayerQuitMessageEvent
import dev.slne.surf.core.core.client.chat.message.ConnectionMessageMode
import dev.slne.surf.core.core.client.chat.service.IgnoreService
import dev.slne.surf.core.paper.chat.message.MessageFormatter
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent

object DisconnectListener : Listener {
    /**
     * Quit messages: called by [dev.slne.surf.core.paper.chat.PaperChatFeature.onPlayerQuit], i.e.
     * at `HIGH` priority by the core's dispatch.
     */
    fun handleQuit(event: PlayerQuitEvent) {
        MessageFormatter.invalidateMentionCache()

        val player = event.player

        // Same rules as on join, see ConnectListener.
        when (connectionMessageMode(player, event.quitMessage())) {
            ConnectionMessageMode.LEAVE_UNTOUCHED -> return
            ConnectionMessageMode.SUPPRESS -> event.quitMessage(null)

            ConnectionMessageMode.ANNOUNCE -> {
                event.quitMessage(null)

                val messageEvent = PlayerQuitMessageEvent(player, createQuitMessage(player))

                if (!messageEvent.call()) {
                    return
                }

                broadcastConnectionMessage(player, messageEvent.message)
            }
        }
    }

    @EventHandler
    fun onPlayerConnectionClose(event: PlayerConnectionCloseEvent) {
        // Right away, not delayed: a later connection of the same player may already have loaded
        // the list again, and cleanup keeps the list of a player who is still online.
        IgnoreService.cleanup(event.playerUniqueId)
        // Spying is network-wide and ends on a network quit, see ChatRedisListener.
    }
}
