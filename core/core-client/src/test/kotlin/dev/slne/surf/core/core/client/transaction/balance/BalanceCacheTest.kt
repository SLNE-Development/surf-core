package dev.slne.surf.core.core.client.transaction.balance

import java.math.BigDecimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class BalanceCacheTest {
    private val maxAge = 30.seconds
    private val start = 1_000_000_000_000L

    @Test
    fun `a balance is stale once its last query is older than the maximum age`() {
        val entry = BalanceCache.CachedBalance()
        entry.nextVersion(start)

        assertFalse(entry.isStale(start + 29.seconds.inWholeNanoseconds, maxAge))
        assertTrue(entry.isStale(start + 30.seconds.inWholeNanoseconds, maxAge))
    }

    @Test
    fun `starting a query makes it fresh again even before the answer arrives`() {
        val entry = BalanceCache.CachedBalance()
        entry.nextVersion(start)
        val later = start + 31.seconds.inWholeNanoseconds

        entry.nextVersion(later)

        assertFalse(entry.isStale(later + 1, maxAge))
    }

    @Test
    fun `an older answer does not overwrite a newer one`() {
        val entry = BalanceCache.CachedBalance()
        val first = entry.nextVersion(start)
        val second = entry.nextVersion(start + 1)

        entry.update(second, BigDecimal.TEN)
        entry.update(first, BigDecimal.ONE)

        assertEquals(BigDecimal.TEN, entry.value)
    }
}
