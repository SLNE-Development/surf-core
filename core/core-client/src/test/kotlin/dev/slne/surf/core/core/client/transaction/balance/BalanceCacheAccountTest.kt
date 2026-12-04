package dev.slne.surf.core.core.client.transaction.balance

import java.time.Duration
import java.util.*
import kotlin.test.Test
import kotlin.test.assertEquals

class BalanceCacheAccountTest {
    @Test
    fun `a missing account is looked up again soon, a found one is kept`() {
        assertEquals(Duration.ofSeconds(30), BalanceCache.accountIdLifetime(Optional.empty()))
        assertEquals(Duration.ofMinutes(10), BalanceCache.accountIdLifetime(Optional.of(UUID.randomUUID())))
    }
}
