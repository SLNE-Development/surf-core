package dev.slne.surf.core.core.common.transaction

import dev.slne.surf.core.api.transaction.currency.CurrencyScale
import dev.slne.surf.core.core.common.transaction.TransactionAmounts.Problem
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.math.BigDecimal

class TransactionAmountsTest {

    @Test
    fun `whole amounts fit an integer currency, trailing zeros included`() {
        assertNull(TransactionAmounts.problem(BigDecimal("1"), CurrencyScale.INTEGER))
        assertNull(TransactionAmounts.problem(BigDecimal("250.00"), CurrencyScale.INTEGER))
        assertNull(TransactionAmounts.problem(1.0.toBigDecimal(), CurrencyScale.INTEGER))
    }

    @Test
    fun `fractions are rejected instead of rounded`() {
        assertEquals(Problem.TOO_MANY_FRACTION_DIGITS, TransactionAmounts.problem(BigDecimal("1.5"), CurrencyScale.INTEGER))
        assertEquals(Problem.TOO_MANY_FRACTION_DIGITS, TransactionAmounts.problem(BigDecimal("0.001"), CurrencyScale.DECIMAL_2))
        assertEquals(Problem.TOO_MANY_FRACTION_DIGITS, TransactionAmounts.problem(BigDecimal("0.00000000001"), CurrencyScale.DECIMAL_2))
        assertNull(TransactionAmounts.problem(BigDecimal("0.01"), CurrencyScale.DECIMAL_2))
    }

    @Test
    fun `zero and negative amounts are rejected instead of sign-corrected`() {
        assertEquals(Problem.NOT_POSITIVE, TransactionAmounts.problem(BigDecimal.ZERO, CurrencyScale.INTEGER))
        assertEquals(Problem.NOT_POSITIVE, TransactionAmounts.problem(BigDecimal("-5"), CurrencyScale.INTEGER))
    }

    @Test
    fun `amounts above the column range are rejected`() {
        assertNull(TransactionAmounts.problem(BigDecimal("9999999999"), CurrencyScale.INTEGER))
        assertEquals(Problem.TOO_LARGE, TransactionAmounts.problem(BigDecimal("99999999999"), CurrencyScale.INTEGER))
        assertEquals(Problem.TOO_LARGE, TransactionAmounts.problem(BigDecimal("10000000000.00"), CurrencyScale.DECIMAL_2))
    }

    @Test
    fun `the error carries the invalid amount code`() {
        val error = TransactionAmounts.errorOrNull(BigDecimal("1.5"), CurrencyScale.INTEGER)

        assertEquals(TransactionAmounts.INVALID_AMOUNT, error?.type)
    }

    @Test
    fun `display values are truncated to the scale`() {
        assertEquals(BigDecimal("0"), CurrencyScale.INTEGER.format(BigDecimal("0.5")))
        assertEquals(BigDecimal("1.99"), CurrencyScale.DECIMAL_2.format(BigDecimal("1.999")))
    }
}
