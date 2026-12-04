package dev.slne.surf.core.core.client.playtime.service

import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayoutKind.EVENT_COIN
import dev.slne.surf.core.core.common.playtime.payout.PlaytimePayoutKind.PAYCHECK
import kotlin.time.Duration.Companion.seconds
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
}
