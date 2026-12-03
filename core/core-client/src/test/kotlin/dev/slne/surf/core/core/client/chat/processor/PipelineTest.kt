package dev.slne.surf.core.core.client.chat.processor

import dev.slne.surf.core.api.chat.message.MessageContext
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.chat.processor.PostChatProcessor
import dev.slne.surf.core.api.chat.processor.PreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.post.AiModerationPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.post.LogPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.post.PrivateMessageSpyPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.SlowChatPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.validate.SpamPreChatProcessor
import dev.slne.surf.core.core.client.chat.config.isAiModerationActive
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test

class PipelineTest {
    private val context = MessageContext(
        MessageData(
            Component.text("hallo"),
            UUID.randomUUID(),
            UUID.randomUUID(),
            UUID.randomUUID(),
            OffsetDateTime.now(),
            "lobby",
            null,
            MessageType.DIRECT
        ),
        false,
        mutableSetOf()
    )

    @Test
    fun `a failing post processor neither fails the caller nor stops the others`() {
        val ran = mutableListOf<String>()
        val processors = listOf(
            PostChatProcessor { ran += "first" },
            PostChatProcessor { error("This request requires apiKey or workloadIdentity") },
            PostChatProcessor { ran += "last" },
        )

        runBlocking { runPostProcessors(context, processors) }

        assertEquals(listOf("first", "last"), ran)
    }

    @Test
    fun `cancellation is not swallowed`() {
        val processors = listOf(PostChatProcessor { throw CancellationException("cancelled") })

        assertThrows(CancellationException::class.java) {
            runBlocking { runPostProcessors(context, processors) }
        }
    }

    @Test
    fun `the AI moderation is only active with an API key`() {
        assertFalse(isAiModerationActive(enabled = true, apiKey = ""))
        assertFalse(isAiModerationActive(enabled = true, apiKey = "  "))
        assertFalse(isAiModerationActive(enabled = false, apiKey = "sk-test"))
        assertTrue(isAiModerationActive(enabled = true, apiKey = "sk-test"))
    }

    private class RecordingPre(
        val name: String,
        val ran: MutableList<String>,
        val cancels: Boolean = false,
        override val order: Int = 0,
    ) : CommittingPreChatProcessor {
        override fun process(context: MessageContext): MessageContext {
            ran += name
            if (cancels) context.cancel()
            return context
        }

        override fun commit(context: MessageContext) {
            ran += "commit $name"
        }
    }

    private fun freshContext() = context.copy(isCancelled = false)

    @Test
    fun `processors only remember a message every processor let pass`() {
        val ran = mutableListOf<String>()
        val processors = listOf(RecordingPre("spam", ran), RecordingPre("slow", ran))

        runBlocking { runPreProcessors(freshContext(), processors) }

        assertEquals(listOf("spam", "slow", "commit spam", "commit slow"), ran)
    }

    @Test
    fun `a message a later processor blocks is remembered by nobody`() {
        val ran = mutableListOf<String>()
        val blocked = mutableListOf<PreChatProcessor>()
        val slow = RecordingPre("slow", ran, cancels = true)
        val processors = listOf(RecordingPre("spam", ran), slow)

        val result = runBlocking { runPreProcessors(freshContext(), processors) { blocked += it } }

        assertTrue(result.isCancelled)
        assertEquals(listOf("spam", "slow"), ran)
        assertEquals(listOf<PreChatProcessor>(slow), blocked)
    }

    @Test
    fun `an already cancelled message runs no processor`() {
        val ran = mutableListOf<String>()
        val blocked = mutableListOf<PreChatProcessor>()

        val result = runBlocking {
            runPreProcessors(freshContext().apply { cancel() }, listOf(RecordingPre("format", ran))) { blocked += it }
        }

        assertTrue(result.isCancelled)
        assertEquals(emptyList<String>(), ran)
        assertEquals(emptyList<PreChatProcessor>(), blocked)
    }

    @AfterEach
    fun clearRegistry() {
        ChatProcessorRegistry.clearProcessors()
    }

    @Test
    fun `the default pipeline logs before the AI moderation and remembers spam and slow chat only on commit`() {
        val ran = mutableListOf<String>()
        ChatProcessorRegistry.clearProcessors()
        ChatProcessorRegistry.registerDefaults(
            RecordingPre("viewers", ran, order = ProcessorOrder.CORRECT_VIEWERS),
            RecordingPre("format", ran, order = ProcessorOrder.FORMAT),
        )

        assertEquals(
            listOf(LogPostChatProcessor, PrivateMessageSpyPostChatProcessor, AiModerationPostChatProcessor),
            ChatProcessorRegistry.postChatProcessors.toList(),
        )

        val pre = ChatProcessorRegistry.preChatProcessors
        assertTrue(SpamPreChatProcessor is CommittingPreChatProcessor && SpamPreChatProcessor in pre)
        assertTrue(SlowChatPreChatProcessor is CommittingPreChatProcessor && SlowChatPreChatProcessor in pre)
        assertEquals(pre.sortedBy { it.order }, pre.toList())
    }
}
