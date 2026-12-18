package dev.slne.surf.core.api.transaction

import dev.slne.surf.api.core.util.SerializableError
import kotlinx.serialization.Serializable

/**
 * Represents the result of a transactional operation.
 *
 * A [TransactionResult] indicates whether a transaction was successful and,
 * if applicable, provides access to the created [Transaction] instances or
 * detailed failure information.
 *
 * @property success whether the transaction completed successfully
 */
@Serializable
public sealed class TransactionResult(public val success: Boolean = false) {

    /**
     * Indicates that a single transaction completed successfully.
     *
     * This is typically returned for deposits or withdrawals.
     *
     * @param transaction the resulting transaction
     */
    @Serializable
    public data class Success(val transaction: Transaction) : TransactionResult(true)

    /**
     * Indicates that a transfer completed successfully.
     *
     * A transfer consists of two linked transactions: one for the sender
     * and one for the receiver.
     *
     * @param senderTransaction the transaction applied to the sender account
     * @param receiverTransaction the transaction applied to the receiver account
     */
    @Serializable
    public data class TransferSuccess(
        val senderTransaction: Transaction,
        val receiverTransaction: Transaction
    ) : TransactionResult(true)

    /**
     * Indicates that the receiver account has insufficient funds.
     */
    @Serializable
    public data object ReceiverInsufficientFunds : TransactionResult()

    /**
     * Indicates that the sender account has insufficient funds.
     */
    @Serializable
    public data object SenderInsufficientFunds : TransactionResult()

    /**
     * Indicates that a database error occurred during transaction processing.
     *
     * @param cause the underlying error
     */
    @Serializable
    public data class DatabaseError(val cause: SerializableError) : TransactionResult()

    /**
     * Indicates that the currency is disabled and the caller did not pass
     * `ignoreDisabled = true`. Nothing was written.
     *
     * @param currencyName the technical name of the disabled currency
     */
    @Serializable
    public data class CurrencyDisabled(val currencyName: String) : TransactionResult()

    /**
     * Indicates that the currency does not allow transfers between accounts
     * ([dev.slne.surf.core.api.transaction.currency.Currency.transferable] is `false`).
     * Nothing was written.
     *
     * @param currencyName the technical name of the transfer-locked currency
     */
    @Serializable
    public data class TransfersLocked(val currencyName: String) : TransactionResult()
}
