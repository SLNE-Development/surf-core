package dev.slne.surf.core.api.transaction

import org.jetbrains.annotations.Unmodifiable
import java.io.Serial
import java.util.*

/**
 * An immediate booking (`deposit`, `withdraw`, `transfer`) was sent, but its outcome is unknown:
 * the request timed out or the connection to the microservice was lost before the answer arrived.
 *
 * The request may still be carried out (it waits in the queue until the request timeout). Do not
 * book again with a new identifier. Either look up the identifiers in [transactionIdentifiers]
 * with [SurfTransactionApi.findTransaction], or repeat the same call with the same `identifier`:
 * the microservice recognizes the repetition and returns the stored result instead of booking
 * twice. For a transfer, the set contains both transaction identifiers; the first is the one the
 * caller passed.
 *
 * @property transactionIdentifiers the identifiers of the request whose outcome is unknown
 * @param cause the transport failure
 */
public class TransactionOutcomeUnknownException(
    transactionIdentifiers: Set<UUID>,
    cause: Throwable
) : RuntimeException(
    "Outcome of the transaction request ${transactionIdentifiers.joinToString()} is unknown",
    cause
) {
    public val transactionIdentifiers: @Unmodifiable Set<UUID> = LinkedHashSet(transactionIdentifiers)

    public companion object {
        @Serial
        private const val serialVersionUID: Long = -2964179130158457419L
    }
}
