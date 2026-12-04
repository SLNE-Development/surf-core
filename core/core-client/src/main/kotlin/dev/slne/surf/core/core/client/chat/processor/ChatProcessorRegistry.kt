package dev.slne.surf.core.core.client.chat.processor

import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.post.AiModerationPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.post.LogPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.post.PrivateMessageSpyPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.IgnorePreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.SlowChatPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.ValidatorPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.validate.CharPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.validate.LinkPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.validate.SpamPreChatProcessor
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The processors of the chat pipeline of this server.
 */
object ChatProcessorRegistry {
    val preChatProcessors = CopyOnWriteArrayList<PreChatProcessor>()
    val postChatProcessors = CopyOnWriteArrayList<PostChatProcessor>()

    private val registrationLock = Any()

    fun clearProcessors() {
        synchronized(registrationLock) {
            preChatProcessors.clear()
            postChatProcessors.clear()
        }
    }

    fun register(preChatProcessor: PreChatProcessor) {
        synchronized(registrationLock) {
            var index = preChatProcessors.size

            for (existing in preChatProcessors.indices) {
                if (preChatProcessors[existing].order > preChatProcessor.order) {
                    index = existing
                    break
                }
            }

            preChatProcessors.add(index, preChatProcessor)
        }
    }

    /**
     * Registers the chat pipeline every platform shares, with the platform's own pre processors
     * [correctViewers] and [format].
     *
     * The post processors run in this order: the history entry is written first because the AI
     * moderation marks it deleted, the spies come before the AI moderation so they do not wait
     * for OpenAI.
     */
    fun registerDefaults(correctViewers: PreChatProcessor, format: PreChatProcessor) {
        register(CharPreChatProcessor)
        register(LinkPreChatProcessor)
        register(SpamPreChatProcessor)
        register(correctViewers)
        register(format)
        register(IgnorePreChatProcessor)
        register(ValidatorPreChatProcessor)
        register(SlowChatPreChatProcessor)

        register(LogPostChatProcessor)
        register(PrivateMessageSpyPostChatProcessor)
        register(AiModerationPostChatProcessor)
    }

    fun register(postChatProcessor: PostChatProcessor) {
        synchronized(registrationLock) {
            postChatProcessors.add(postChatProcessor)
        }
    }

    /** Removes [preChatProcessor] (by identity); whether it was registered. */
    fun unregister(preChatProcessor: PreChatProcessor): Boolean = synchronized(registrationLock) {
        preChatProcessors.removeIf { it === preChatProcessor }
    }

    /** Removes [postChatProcessor] (by identity); whether it was registered. */
    fun unregister(postChatProcessor: PostChatProcessor): Boolean = synchronized(registrationLock) {
        postChatProcessors.removeIf { it === postChatProcessor }
    }
}
