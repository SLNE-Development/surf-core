package dev.slne.surf.core.paper.chat.listener

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.paper.event.common.connection.PlayerJoinMessageEvent
import dev.slne.surf.core.core.client.chat.config.chatConfig
import dev.slne.surf.core.core.client.chat.message.ConnectionMessageMode
import dev.slne.surf.core.core.client.chat.service.IgnoreService
import dev.slne.surf.core.paper.chat.hook.MiniPlaceholdersHook
import dev.slne.surf.core.paper.chat.message.MessageFormatter
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent
import dev.slne.surf.core.core.common.util.runCatchingCancellable
import dev.slne.surf.core.paper.coroutine.launchIo
import dev.slne.surf.core.paper.plugin
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent

/** How long the configuration phase waits for the ignore list (it blocks the login thread). */
private val IGNORE_LIST_TIMEOUT = 2.seconds

object ConnectListener : Listener {
    /**
     * Loads the ignore list while the player configures, bounded like the other configure
     * handlers: a slow or unreachable microservice must not hold every login for the RPC
     * library's 60 s. Without an answer in time the list is loaded in the background instead.
     */
    @EventHandler
    fun onAsyncPlayerConnectionConfigure(event: AsyncPlayerConnectionConfigureEvent) {
        val uuid = event.connection.profile.id ?: error("Player has no UUID")
        val loaded = runBlocking {
            withTimeoutOrNull(IGNORE_LIST_TIMEOUT) {
                runCatchingCancellable { IgnoreService.loadIgnoreList(uuid) }
                    .onFailure { plugin.componentLogger.warn("Could not load the ignore list of $uuid", it) }
                    .isSuccess
            }
        }
        if (loaded != true) {
            plugin.launchIo {
                runCatchingCancellable { IgnoreService.loadIgnoreList(uuid) }
                    .onFailure { plugin.componentLogger.warn("Could not load the ignore list of $uuid in the background", it) }
            }
        }
    }

    /**
     * Join messages: called by [dev.slne.surf.core.paper.chat.PaperChatFeature.onPlayerJoin], i.e.
     * at `HIGH` priority by the core's dispatch, after vanish decided about the player.
     */
    fun handleJoin(event: PlayerJoinEvent) {
        MessageFormatter.invalidateMentionCache()

        val player = event.player

        // A message another plugin removed stays removed, and the
        // surf event, our message and the MOTD only follow an announcement (enabled, not vanished,
        // event not cancelled). broadcastConnectionMessage decides who sees our message.
        when (connectionMessageMode(player, event.joinMessage())) {
            ConnectionMessageMode.LEAVE_UNTOUCHED -> return
            ConnectionMessageMode.SUPPRESS -> event.joinMessage(null)

            ConnectionMessageMode.ANNOUNCE -> {
                event.joinMessage(null)

                val messageEvent = PlayerJoinMessageEvent(player, createJoinMessage(player))

                if (!messageEvent.call()) {
                    return
                }

                broadcastConnectionMessage(player, messageEvent.message)
                sendChatMotd(player)
            }
        }
    }

    private fun sendChatMotd(player: Player) {
        if (!chatConfig.chatMotdConfig.enabled) {
            return
        }

        player.sendText {
            append(MiniPlaceholdersHook.parse(player, chatConfig.chatMotdConfig.message))
        }
    }
}
