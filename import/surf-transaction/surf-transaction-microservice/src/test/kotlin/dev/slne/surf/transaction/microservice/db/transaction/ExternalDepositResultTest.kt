package dev.slne.surf.transaction.microservice.db.transaction

import dev.slne.surf.transaction.core.common.transaction.ExternalDepositResult
import dev.slne.surf.transaction.core.common.transaction.ExternalDeposits
import dev.slne.surf.transaction.microservice.db.transaction.access.TransactionWriteResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.util.UUID

class ExternalDepositResultTest {
    private val reference = "tbx-1-funken500"
    private val deposit = ExternalDeposits.transaction(
        UUID.randomUUID(),
        "funken",
        BigDecimal("500"),
        reference
    )

    @Test
    fun `a new write is credited`() {
        assertEquals(
            ExternalDepositResult.Credited(deposit),
            TransactionWriteResult.Written(listOf(deposit)).asExternalDepositResult(reference)
        )
    }

    @Test
    fun `a replayed write is reported as already credited`() {
        assertEquals(
            ExternalDepositResult.AlreadyCredited(deposit),
            TransactionWriteResult.Written(listOf(deposit), replayed = true)
                .asExternalDepositResult(reference)
        )
    }

    @Test
    fun `an identifier conflict means the reference was used for another deposit`() {
        assertEquals(
            ExternalDepositResult.ReferenceConflict(reference),
            TransactionWriteResult.IdentifierConflict(deposit.identifier)
                .asExternalDepositResult(reference)
        )
    }

    @Test
    fun `an unknown account or currency is an invalid request`() {
        assertTrue(
            TransactionWriteResult.UnknownAccountOrCurrency.asExternalDepositResult(reference)
                    is ExternalDepositResult.InvalidRequest
        )
    }
}
