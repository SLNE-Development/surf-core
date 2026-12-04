package dev.slne.surf.core.core.client.transaction

import dev.slne.surf.core.api.transaction.TransactionOutcomeUnknownException
import dev.slne.surf.rabbitmq.api.exception.SurfRabbitConnectionException
import dev.slne.surf.rabbitmq.api.exception.SurfRabbitRequestTimeoutException
import java.util.*
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class TransactionRequestsTest {
    private val identifiers = setOf(UUID.randomUUID(), UUID.randomUUID())

    private fun send(request: suspend () -> String) = runBlocking {
        sendKeepingIdentifiers(identifiers, request) { TransactionOutcomeUnknownException(identifiers, it) }
    }

    @Test
    fun `a timed out request hands out its identifiers`() {
        val failure = assertThrows<TransactionOutcomeUnknownException> {
            send { throw SurfRabbitRequestTimeoutException(null, 60.seconds) }
        }

        assertEquals(identifiers, failure.transactionIdentifiers)
    }

    @Test
    fun `a lost connection hands out its identifiers`() {
        val failure = assertThrows<TransactionOutcomeUnknownException> {
            send { throw SurfRabbitConnectionException("down") }
        }

        assertEquals(identifiers, failure.transactionIdentifiers)
    }

    @Test
    fun `other failures and answers pass unchanged`() {
        assertThrows<IllegalStateException> { send { throw IllegalStateException("bug") } }
        assertEquals("ok", send { "ok" })
    }
}
