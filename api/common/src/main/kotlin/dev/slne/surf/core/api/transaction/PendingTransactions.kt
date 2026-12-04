package dev.slne.surf.core.api.transaction

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

/**
 * Shared configuration for pending financial transactions.
 */
public object PendingTransactions {
    /**
     * The default lifetime of a pending reservation: five minutes.
     *
     * A reservation that expires before its commit arrives is final ([TransactionCommitResult.Expired])
     * and frees the amount, even when the external operation already happened. The default
     * therefore leaves room for the block plus a reservation and a commit RPC that each may take up
     * to a minute; the price is that the amount of an abandoned reservation (crash, cancellation)
     * stays blocked that long. Callers should choose a shorter or longer timeout when the external
     * operation has a known service-level deadline.
     */
    public val DEFAULT_TIMEOUT: Duration = 5.minutes
}
