package dev.slne.surf.core.core.common.transaction

import dev.slne.surf.core.api.transaction.data.TransactionData
import java.math.BigDecimal
import java.util.*

/**
 * Rules for deposits triggered by an external system (e.g. a web shop) that must be credited at
 * most once per external reference.
 *
 * The transaction identifier is derived deterministically from the reference (name-based UUID,
 * version 3). The identifier column is unique, so the database itself rejects a second deposit
 * with the same reference, even when several microservice instances process it concurrently.
 * Randomly generated identifiers are version 4 UUIDs and can therefore never collide with a
 * derived one.
 */
object ExternalDeposits {
    /** The transaction data key under which the external reference is stored for auditing. */
    const val REFERENCE_DATA_KEY = "external.reference"

    /** The maximum accepted length of an external reference. */
    const val MAX_REFERENCE_LENGTH = 128

    /**
     * Namespace of the derived identifiers. Kept from surf-transaction on purpose: changing it
     * would let references credited before the merge into surf-core be credited a second time.
     */
    private const val IDENTIFIER_NAMESPACE = "surf-transaction:external-deposit:"

    /**
     * Returns the trimmed [raw] reference, or `null` if it is blank, longer than
     * [MAX_REFERENCE_LENGTH] or contains whitespace or control characters.
     */
    fun normalizeReference(raw: String): String? {
        val reference = raw.trim()
        if (reference.isEmpty() || reference.length > MAX_REFERENCE_LENGTH) return null
        if (reference.any { it.isWhitespace() || it.isISOControl() }) return null

        return reference
    }

    /** The transaction identifier every deposit with [reference] uses. */
    fun transactionIdentifier(reference: String): UUID =
        UUID.nameUUIDFromBytes((IDENTIFIER_NAMESPACE + reference).toByteArray(Charsets.UTF_8))

    /**
     * Builds the committed deposit of [amount] into [accountId] for [reference].
     *
     * The deposit ignores the currency minimum and a disabled currency: the external payment has
     * already been received and must be credited. Its data contains only the reference, so a
     * retry builds an identical transaction and is recognized as already credited.
     *
     * @throws IllegalArgumentException if [reference] is not normalized or [amount] is not positive
     */
    fun transaction(
        accountId: UUID,
        currencyName: String,
        amount: BigDecimal,
        reference: String
    ): TransactionImpl {
        require(normalizeReference(reference) == reference) { "Invalid external reference" }
        require(amount.signum() > 0) { "External deposits must have a positive amount" }

        return TransactionImpl(
            identifier = transactionIdentifier(reference),
            initiator = null,
            senderAccountId = null,
            receiverAccountId = accountId,
            currencyName = currencyName,
            amount = amount,
            data = setOf(TransactionData.of(REFERENCE_DATA_KEY, reference)),
            ignoreMinimumAmount = true,
            ignoreDisabledCurrency = true
        )
    }
}
