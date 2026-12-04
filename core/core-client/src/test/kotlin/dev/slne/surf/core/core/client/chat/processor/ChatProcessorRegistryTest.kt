package dev.slne.surf.core.core.client.chat.processor

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ChatProcessorRegistryTest {
    private fun pre(order: Int) = object : PreChatProcessor {
        override val order = order
        override fun process(context: MessageContext) = context
    }

    @AfterEach
    fun clear() = ChatProcessorRegistry.clearProcessors()

    @Test
    fun `unregistering removes exactly the registered processor and keeps the order`() {
        val first = pre(1)
        val second = pre(2)
        val third = pre(3)
        ChatProcessorRegistry.register(third)
        ChatProcessorRegistry.register(first)
        ChatProcessorRegistry.register(second)

        assertTrue(ChatProcessorRegistry.unregister(second))
        assertEquals(listOf(first, third), ChatProcessorRegistry.preChatProcessors.toList())
        assertFalse(ChatProcessorRegistry.unregister(second))
    }

    @Test
    fun `post processors are removed by identity`() {
        val a = PostChatProcessor { }
        val b = PostChatProcessor { }
        ChatProcessorRegistry.register(a)
        ChatProcessorRegistry.register(b)

        assertTrue(ChatProcessorRegistry.unregister(a))
        assertEquals(listOf(b), ChatProcessorRegistry.postChatProcessors.toList())
    }
}
