package dev.slne.surf.core.paper.chat.listener

import com.github.benmanes.caffeine.cache.Caffeine
import dev.slne.surf.api.core.messages.adventure.uuidOrNull
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.core.client.chat.message.MessageRedirectorRegistry
import dev.slne.surf.core.core.client.chat.processor.runPostProcessors
import dev.slne.surf.core.core.client.chat.processor.runPreProcessors
import dev.slne.surf.core.paper.plugin
import io.papermc.paper.event.player.AsyncChatEvent
import java.time.OffsetDateTime
import java.util.*
import dev.slne.surf.core.paper.coroutine.launchIo
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener

/** How long a chat event fired on the server thread may block it for the pre-processors. */
private val SYNC_PRE_PROCESSING_TIMEOUT = 500.milliseconds

object AsyncChatListener : Listener {
    /** The pre processed messages of the chat events still being handled, until [onAsyncChatMonitor]. */
    private val pending = Caffeine.newBuilder()
        .weakKeys()
        .build<AsyncChatEvent, MessageData>()

    @EventHandler
    fun onAsyncChat(event: AsyncChatEvent) {
        val signedMessage = event.signedMessage()
        val data = MessageData(
            event.message(),
            UUID.randomUUID(),
            event.player.uniqueId,
            null,
            OffsetDateTime.now(),
            SurfCoreApi.getCurrentServerName(),
            signedMessage.signature(),
            MessageType.GLOBAL
        )

        // The event must be modified before this handler returns, so pre-processing blocks. An
        // event another plugin already cancelled is not processed at all. A
        // plugin calling player.chat(…) fires this event on the server thread: block that only
        // briefly, and drop the message when its checks could not run in time.
        val context = MessageContext(data, event.isCancelled, event.viewers())
        val result = if (event.isAsynchronous) {
            runBlocking { runPreProcessors(context) }
        } else {
            runBlocking { withTimeoutOrNull(SYNC_PRE_PROCESSING_TIMEOUT) { runPreProcessors(context) } } ?: run {
                plugin.componentLogger.warn("Dropped a synchronous chat message of ${event.player.name}: its checks took longer than $SYNC_PRE_PROCESSING_TIMEOUT")
                event.isCancelled = true
                return
            }
        }

        if (result.isCancelled) {
            event.isCancelled = true
        } else {
            event.renderer { _, _, _, viewer ->
                viewer.uuidOrNull()?.let { result.render(it, viewer) } ?: event.message()
            }
        }

        pending.put(event, result.messageData)
    }

    /**
     * Starts the post processing once every other plugin had its say, with the final cancel state:
     * a message another plugin cancels after [onAsyncChat] was never shown and is neither logged
     * nor moderated.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    fun onAsyncChatMonitor(event: AsyncChatEvent) {
        val processedData = pending.asMap().remove(event) ?: return
        val signedMessage = event.signedMessage()
        val postContext = MessageContext(processedData, event.isCancelled, event.viewers())

        plugin.launchIo {
            runPostProcessors(postContext)

            MessageRedirectorRegistry.redirectors.forEach {
                it.redirectMessage(signedMessage, processedData)
            }
        }
    }
}
