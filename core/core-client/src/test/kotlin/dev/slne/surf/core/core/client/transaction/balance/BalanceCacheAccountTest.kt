package dev.slne.surf.core.core.client.transaction.balance

import java.util.*
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BalanceCacheAccountTest {
    @Test
    fun `only a missing account is looked up again`() {
        assertTrue(BalanceCache.needsAccountRecheck(Optional.empty()))
        assertFalse(BalanceCache.needsAccountRecheck(Optional.of(UUID.randomUUID())))
    }
}
