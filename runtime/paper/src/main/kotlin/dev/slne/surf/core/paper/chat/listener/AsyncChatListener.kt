package dev.slne.surf.core.paper.chat.listener

import com.github.benmanes.caffeine.cache.Caffeine
import com.github.shynixn.mccoroutine.folia.launch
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
import kotlinx.coroutines.runBlocking
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener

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
        // event another plugin already cancelled is not processed at all.
        val result = runBlocking {
            runPreProcessors(MessageContext(data, event.isCancelled, event.viewers()))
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

        plugin.launch {
            runPostProcessors(postContext)

            MessageRedirectorRegistry.redirectors.forEach {
                it.redirectMessage(signedMessage, processedData)
            }
        }
    }
}
