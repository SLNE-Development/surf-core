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
import dev.slne.surf.core.core.client.chat.processor.pre.validate.SpamGuard
import dev.slne.surf.core.core.client.chat.processor.pre.validate.SpamPreChatProcessor
import dev.slne.surf.core.core.client.chat.processor.pre.validate.SpamVerdict
import dev.slne.surf.core.core.client.chat.config.isAiModerationActive
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.yield
import kotlinx.coroutines.awaitAll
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

        override fun release(context: MessageContext) {
            ran += "release $name"
        }
    }

    private fun freshContext() = MessageContext(context.messageData, false, context.viewers, context.render)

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
        assertEquals(listOf("spam", "slow", "release spam", "release slow"), ran)
        assertEquals(listOf<PreChatProcessor>(slow), blocked)
    }

    @Test
    fun `a message a processor fails on is released`() {
        val ran = mutableListOf<String>()
        val failing = object : PreChatProcessor {
            override val order = 0
            override fun process(context: MessageContext): MessageContext = error("ignore check failed")
        }
        val processors = listOf(RecordingPre("spam", ran), failing, RecordingPre("slow", ran))

        assertThrows(IllegalStateException::class.java) {
            runBlocking { runPreProcessors(freshContext(), processors) }
        }
        assertEquals(listOf("spam", "release spam", "release slow"), ran)
    }

    @Test
    fun `concurrent direct messages of one sender cannot all pass the spam protection`() {
        val sender = UUID.randomUUID()
        val gate = CompletableDeferred<Unit>()
        val guard = SpamGuard(intervalMillis = { 3_000 }, amount = { 3 })
        // The spam protection as SpamPreChatProcessor runs it, without the chat platform.
        val spam = object : CommittingPreChatProcessor {
            override val order = ProcessorOrder.VALIDATE
            override fun process(context: MessageContext): MessageContext {
                val data = context.messageData
                if (guard.check(data.sender, data.messageUuid, data.plainMessage) != SpamVerdict.ALLOWED) context.cancel()
                return context
            }

            override fun commit(context: MessageContext) = guard.record(context.messageData.sender, context.messageData.messageUuid)
            override fun release(context: MessageContext) = guard.release(context.messageData.sender, context.messageData.messageUuid)
        }
        // Stands in for the ignore check, which waits for the microservice for direct messages.
        val waitsForIgnoreCheck = object : PreChatProcessor {
            override val order = ProcessorOrder.IGNORE
            override fun process(context: MessageContext) = context
            override suspend fun processAsync(context: MessageContext): MessageContext {
                gate.await()
                return context
            }
        }
        val processors = listOf(spam, waitsForIgnoreCheck)

        fun directMessage() = MessageContext(
            context.messageData.copy(messageUuid = UUID.randomUUID(), sender = sender),
            false,
            mutableSetOf()
        )

        val results = runBlocking {
            val sends = (1..3).map { async { runPreProcessors(directMessage(), processors) } }
            yield()
            gate.complete(Unit)
            sends.awaitAll()
        }

        // The same text three times: the first passes, the others are repeats of it.
        assertEquals(1, results.count { !it.isCancelled })
        assertEquals(SpamVerdict.REPEATED, guard.check(sender, UUID.randomUUID(), "hallo"))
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
