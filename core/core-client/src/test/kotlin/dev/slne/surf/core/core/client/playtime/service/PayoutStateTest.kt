package dev.slne.surf.core.core.client.playtime.service

import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayoutKind.EVENT_COIN
import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayoutKind.PAYCHECK
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PayoutStateTest {
    @Test
    fun `only one payout per kind runs at a time`() {
        val state = PayoutState()

        assertTrue(state.tryStart(PAYCHECK, nowNanos = 0))
        assertFalse(state.tryStart(PAYCHECK, nowNanos = 0))
        assertTrue(state.tryStart(EVENT_COIN, nowNanos = 0))

        state.finish(PAYCHECK)
        assertTrue(state.tryStart(PAYCHECK, nowNanos = 0))
    }

    @Test
    fun `a failed payout waits for its retry delay`() {
        val state = PayoutState()
        assertTrue(state.tryStart(PAYCHECK, nowNanos = 0))
        state.retryLater(PAYCHECK, 30.seconds, nowNanos = 0)
        state.finish(PAYCHECK)

        assertFalse(state.tryStart(PAYCHECK, nowNanos = 29.seconds.inWholeNanoseconds))
        assertTrue(state.tryStart(PAYCHECK, nowNanos = 30.seconds.inWholeNanoseconds))
    }

    @Test
    fun `nothing is due before the marks are loaded`() {
        val state = PayoutState()

        assertEquals(emptyList<PayoutStep>(), state.dueSteps(mapOf(PAYCHECK to 3600L), playtime = 7200, nowNanos = 0))
    }

    @Test
    fun `a kind enabled after the load gets its initial mark instead of being skipped`() {
        val state = PayoutState().apply { marks = ConcurrentHashMap() } // nothing was enabled at join

        val steps = state.dueSteps(mapOf(EVENT_COIN to 3600L), playtime = 5000, nowNanos = 0)

        assertEquals(listOf(PayoutStep.CreateMark(EVENT_COIN, 3600)), steps)
        // while the mark is stored, the kind is not started again
        assertEquals(emptyList<PayoutStep>(), state.dueSteps(mapOf(EVENT_COIN to 3600L), playtime = 5001, nowNanos = 0))

        state.marks!![EVENT_COIN] = 3600
        state.finish(EVENT_COIN)

        assertEquals(emptyList<PayoutStep>(), state.dueSteps(mapOf(EVENT_COIN to 3600L), playtime = 7199, nowNanos = 0))
        assertEquals(
            listOf(PayoutStep.Pay(EVENT_COIN, 7200)),
            state.dueSteps(mapOf(EVENT_COIN to 3600L), playtime = 7200, nowNanos = 0)
        )
    }

    @Test
    fun `a kind with a mark is paid at its next boundary`() {
        val state = PayoutState().apply { marks = ConcurrentHashMap(mapOf(PAYCHECK to 3600L)) }

        val steps = state.dueSteps(mapOf(PAYCHECK to 3600L, EVENT_COIN to 1800L), playtime = 7200, nowNanos = 0)

        assertEquals(listOf(PayoutStep.Pay(PAYCHECK, 7200), PayoutStep.CreateMark(EVENT_COIN, 7200)), steps)
    }
}
