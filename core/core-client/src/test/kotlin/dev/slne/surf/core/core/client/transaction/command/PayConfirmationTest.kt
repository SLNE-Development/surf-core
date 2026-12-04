package dev.slne.surf.core.core.client.transaction.command

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class PayConfirmationTest {
    @Test
    fun `the first answer counts and the dialog stays open for the outcome`() = runBlocking {
        var closed = 0
        val confirmed = awaitConfirmation(timeout = 5.seconds, close = { closed++ }) { answer ->
            answer(true)
            answer(false)
        }

        assertTrue(confirmed)
        assertEquals(0, closed)
    }

    @Test
    fun `no answer in time declines and closes the dialog`() = runBlocking {
        var closed = 0
        val confirmed = awaitConfirmation(timeout = 50.milliseconds, close = { closed++ }) { }

        assertFalse(confirmed)
        assertEquals(1, closed)
    }

    @Test
    fun `a notice replaces the dialog`() = runBlocking {
        var closed = 0
        val shown = mutableListOf<PayOutcome>()
        val notice = PayOutcome.Notice(Component.text("t"), Component.text("b"))

        completePayment(close = { closed++ }, show = { shown += it }) { notice }

        assertEquals(listOf<PayOutcome>(notice), shown)
        assertEquals(0, closed)
    }

    @Test
    fun `a chat outcome and a failing payment close the dialog`() = runBlocking {
        var closed = 0
        completePayment(close = { closed++ }, show = { }) { PayOutcome.Chat(Component.text("m")) }
        assertEquals(1, closed)

        closed = 0
        assertThrows<IllegalStateException> {
            runBlocking { completePayment(close = { closed++ }, show = { }) { error("boom") } }
        }
        assertEquals(1, closed)
    }
}
