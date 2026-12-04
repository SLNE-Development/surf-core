package dev.slne.surf.core.microservice.transaction.db.transaction.support

import dev.slne.surf.api.core.util.SerializableError
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.monitoring.error.Capture
import dev.slne.surf.monitoring.error.ErrorDetails
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.core.core.common.transaction.ExternalDeposits
import dev.slne.surf.database.libs.io.r2dbc.spi.R2dbcDataIntegrityViolationException
import java.util.*

internal object TransactionErrors {
    private val log = logger()

    fun invalidTransferPair() = SerializableError(
        "INVALID_TRANSFER_DATA",
        "Transfer sides must use distinct identifiers, the same initiator and currency, " +
                "opposite non-zero amounts, and mirrored accounts"
    )

    fun unknownAccountOrCurrency() = SerializableError(
        "ACCOUNT_OR_CURRENCY_NOT_FOUND",
        "An account or currency referenced by the transaction does not exist"
    )

    fun identifierConflict(identifier: UUID) = SerializableError(
        "TRANSACTION_IDENTIFIER_CONFLICT",
        "Transaction identifier $identifier already belongs to different data or state"
    )

    /**
     * A constraint other than the identifier uniqueness failed. The driver message (SQL, constraint
     * names) stays in the microservice log; the caller gets the SQL state only.
     */
    fun constraintViolation(violation: R2dbcDataIntegrityViolationException): SerializableError {
        log.atWarning().withCause(violation).log("A transaction write violated a database constraint")
        return SerializableError(
            "TRANSACTION_CONSTRAINT_VIOLATION",
            "The transaction violates a database constraint${violation.sqlStateSuffix()}"
        )
    }

    fun invalidExternalDeposit() = SerializableError(
        "INVALID_EXTERNAL_DEPOSIT",
        "External deposits need a positive amount and a reference of 1-" +
                "${ExternalDeposits.MAX_REFERENCE_LENGTH} characters without whitespace"
    )

    fun unexpectedWriteOutcome(outcome: Any) = SerializableError(
        "UNEXPECTED_WRITE_OUTCOME",
        "Unexpected write outcome $outcome"
    )

    /**
     * An unexpected failure of [operation], reported and logged here, where the stack trace and the
     * SQL are; the caller only gets the error code to find it (no exception details,
     * SQL or driver messages cross the RPC boundary).
     */
    fun unexpected(cause: Exception, operation: String): SerializableError {
        val code = SurfErrorReporter.report(
            cause,
            Capture.RPC,
            ErrorDetails(feature = "transaction", tags = mapOf("transaction.operation" to operation))
        )
        log.atSevere().withCause(cause).log("Unexpected failure of %s (code %s)", operation, code)
        return SerializableError(
            "DATABASE_ERROR",
            "Unexpected failure of $operation in the microservice (code $code)"
        )
    }

    private fun R2dbcDataIntegrityViolationException.sqlStateSuffix(): String =
        sqlState?.takeIf(String::isNotBlank)?.let { " (SQL state $it)" }.orEmpty()
}
