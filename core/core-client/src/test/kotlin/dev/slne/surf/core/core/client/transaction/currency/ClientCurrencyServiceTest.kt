package dev.slne.surf.core.core.client.transaction.currency

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ClientCurrencyServiceTest {
    @Test
    fun `the retry delay doubles up to one minute`() {
        assertEquals(10.seconds, ClientCurrencyService.nextRetry(5.seconds))
        assertEquals(40.seconds, ClientCurrencyService.nextRetry(20.seconds))
        assertEquals(1.minutes, ClientCurrencyService.nextRetry(40.seconds))
        assertEquals(1.minutes, ClientCurrencyService.nextRetry(1.minutes))
    }

    @Test
    fun `currency events before the first load are ignored instead of failing`() {
        ClientCurrencyService.updateCurrencyEnabled("funken", false)
        ClientCurrencyService.updateCurrencyTransferable("funken", false)
        ClientCurrencyService.updateDefaultCurrency("funken")
    }
}
