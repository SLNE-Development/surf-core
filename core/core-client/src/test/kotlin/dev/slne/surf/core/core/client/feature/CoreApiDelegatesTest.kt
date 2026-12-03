package dev.slne.surf.core.core.client.feature

import dev.slne.surf.core.core.common.clan.CoreClanApi
import dev.slne.surf.core.core.common.transaction.CoreTransactionApi
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

/**
 * The companions of the internal API interfaces delegate to the client implementation. They must
 * not cast the feature-guard proxy of the public API, which does not implement them.
 */
class CoreApiDelegatesTest {
    @Test
    fun `the clan delegate initialises`() {
        assertNotNull(CoreClanApi.Companion)
    }

    @Test
    fun `the transaction delegate initialises`() {
        assertNotNull(CoreTransactionApi.Companion)
    }
}
