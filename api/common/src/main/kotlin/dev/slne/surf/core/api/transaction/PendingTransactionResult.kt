package dev.slne.surf.core.api.transaction

import dev.slne.surf.api.core.util.SerializableError
import kotlinx.serialization.Serializable

/**
 * The result of atomically creating a durable pending transaction reservation.
 */
@Serializable
public sealed class PendingTransactionResult {

    /**
     * A single pending deposit or withdrawal was created.
     *
     * @property transaction the immutable pending transaction snapshot
     */
    @Serializable
    public data class Created(val transaction: Transaction) : PendingTransactionResult()

    /**
     * Both sides of a pending transfer were created as one atomic reservation.
     *
     * Calling `commit` or `rollback` on either transaction transitions both sides atomically.
     *
     * @property senderTransaction the reserved withdrawal from the sender
     * @property receiverTransaction the deferred deposit to the receiver
     */
    @Serializable
    public data class TransferCreated(
        val senderTransaction: Transaction,
        val receiverTransaction: Transaction
    ) : PendingTransactionResult()

    /** The receiver-side account would fall below the configured currency minimum. */
    @Serializable
    public data object ReceiverInsufficientFunds : PendingTransactionResult()

    /** The transfer sender would fall below the configured currency minimum. */
    @Serializable
    public data object SenderInsufficientFunds : PendingTransactionResult()

    /** The supplied timeout was not finite or could not represent at least one millisecond. */
    @Serializable
    public data object InvalidTimeout : PendingTransactionResult()

    /**
     * The reservation request was internally inconsistent or referenced missing data.
     *
     * Examples include an identifier collision, a missing account or currency, or malformed
     * transfer sides. Infrastructure and database failures are thrown by the RPC call instead.
     *
     * @property cause stable validation code and description
     */
    @Serializable
    public data class InvalidRequest(val cause: SerializableError) : PendingTransactionResult()

    /**
     * The currency is disabled and the caller did not pass `ignoreDisabled = true`.
     * Nothing was reserved.
     *
     * @property currencyName the technical name of the disabled currency
     */
    @Serializable
    public data class CurrencyDisabled(val currencyName: String) : PendingTransactionResult()

    /**
     * The currency does not allow transfers between accounts
     * ([dev.slne.surf.core.api.transaction.currency.Currency.transferable] is `false`).
     * Nothing was reserved.
     *
     * @property currencyName the technical name of the transfer-locked currency
     */
    @Serializable
    public data class TransfersLocked(val currencyName: String) : PendingTransactionResult()
}
