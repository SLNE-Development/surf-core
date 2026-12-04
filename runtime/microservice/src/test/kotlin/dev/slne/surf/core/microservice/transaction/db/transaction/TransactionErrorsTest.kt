package dev.slne.surf.core.microservice.transaction.db.transaction

import dev.slne.surf.core.microservice.transaction.db.transaction.support.TransactionErrors
import dev.slne.surf.database.libs.io.r2dbc.spi.R2dbcDataIntegrityViolationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Errors that cross the RPC boundary carry codes, never SQL or driver details. */
class TransactionErrorsTest {
    private val sql = "insert into \"surf-transaction\".transactions (identifier) values (...)"

    @Test
    fun `unexpected failures only carry an error code`() {
        val error = TransactionErrors.unexpected(IllegalStateException("syntax error at $sql"), "transfer")

        assertEquals("DATABASE_ERROR", error.type)
        assertFalse(error.toString().contains(sql), error.toString())
        assertTrue(error.message.orEmpty().contains("transfer"), error.toString())
        assertTrue(Regex("code [^ )]+").containsMatchIn(error.message.orEmpty()), error.toString())
        assertNull(error.cause)
    }

    @Test
    fun `constraint violations keep the SQL state but not the driver message`() {
        val error = TransactionErrors.constraintViolation(
            R2dbcDataIntegrityViolationException("duplicate key value violates $sql", "23505", 0)
        )

        assertTrue(error.toString().contains("23505"), error.toString())
        assertFalse(error.toString().contains(sql), error.toString())
        assertNull(error.cause)
    }
}
