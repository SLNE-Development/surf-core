package dev.slne.surf.core.core.client.playtime.service

import dev.slne.surf.core.core.client.util.retryWithBackoff
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The payout load retries while this server is not in the catalog yet (review: PayCheckService). */
class CatalogWaitTest {
    @Test
    fun `a catalog wait that times out is retried like any other failure`() = runBlocking {
        var calls = 0
        val failures = mutableListOf<Exception>()

        val result = retryWithBackoff(
            attempts = 5,
            initialDelay = 1.milliseconds,
            onFailure = { _, e -> failures += e },
        ) {
            calls++
            awaitCatalogRegistration(timeout = 5.milliseconds) {
                if (calls < 3) awaitCancellation()
            }
            "loaded"
        }

        assertEquals("loaded", result)
        assertEquals(3, calls)
        assertEquals(2, failures.size)
        assertTrue(failures.all { it is IllegalStateException })
    }
}
