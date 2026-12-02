package dev.slne.surf.transaction.core.common.transaction

import dev.slne.surf.transaction.api.transaction.data.TransactionData
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.UUID

class ExternalDepositsTest {

    @Test
    fun `references are trimmed`() {
        assertEquals(
            "tbx-123-funken500",
            ExternalDeposits.normalizeReference("  tbx-123-funken500 ")
        )
    }

    @Test
    fun `blank, too long and whitespace containing references are rejected`() {
        val maxLength = ExternalDeposits.MAX_REFERENCE_LENGTH

        assertNull(ExternalDeposits.normalizeReference(""))
        assertNull(ExternalDeposits.normalizeReference("   "))
        assertNull(ExternalDeposits.normalizeReference("tbx 123"))
        assertNull(ExternalDeposits.normalizeReference("tbx" + Char(0) + "123"))
        assertNull(ExternalDeposits.normalizeReference("a".repeat(maxLength + 1)))
        assertEquals(maxLength, ExternalDeposits.normalizeReference("a".repeat(maxLength))?.length)
    }

    @Test
    fun `the identifier is stable per reference and differs between references`() {
        val first = ExternalDeposits.transactionIdentifier("tbx-1")

        assertEquals(first, ExternalDeposits.transactionIdentifier("tbx-1"))
        assertNotEquals(first, ExternalDeposits.transactionIdentifier("tbx-2"))
        assertNotEquals(first, ExternalDeposits.transactionIdentifier("TBX-1"))
    }

    @Test
    fun `derived identifiers can never collide with random identifiers`() {
        assertEquals(3, ExternalDeposits.transactionIdentifier("tbx-1").version())
        assertEquals(4, UUID.randomUUID().version())
    }

    @Test
    fun `retried deposits build identical transactions`() {
        val account = UUID.randomUUID()
        val first = ExternalDeposits.transaction(account, "funken", BigDecimal("500"), "tbx-1")
        val retry = ExternalDeposits.transaction(account, "funken", BigDecimal("500"), "tbx-1")

        assertEquals(first, retry)
    }

    @Test
    fun `deposit credits the account and stores the reference`() {
        val account = UUID.randomUUID()
        val transaction =
            ExternalDeposits.transaction(account, "funken", BigDecimal("250"), "tbx-7")

        assertEquals(ExternalDeposits.transactionIdentifier("tbx-7"), transaction.identifier)
        assertNull(transaction.initiator)
        assertNull(transaction.senderAccountId)
        assertEquals(account, transaction.receiverAccountId)
        assertEquals(0, BigDecimal("250").compareTo(transaction.amount))
        assertEquals(
            setOf(TransactionData.of(ExternalDeposits.REFERENCE_DATA_KEY, "tbx-7")),
            transaction.data
        )
        assertTrue(transaction.ignoreDisabledCurrency)
        assertTrue(transaction.ignoreMinimumAmount)
    }

    @Test
    fun `invalid deposits are rejected`() {
        val account = UUID.randomUUID()

        assertThrows(IllegalArgumentException::class.java) {
            ExternalDeposits.transaction(account, "funken", BigDecimal.ZERO, "tbx-1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ExternalDeposits.transaction(account, "funken", BigDecimal("-5"), "tbx-1")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ExternalDeposits.transaction(account, "funken", BigDecimal.TEN, " tbx-1")
        }
    }
}
