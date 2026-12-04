package dev.slne.surf.core.core.common.transaction

import dev.slne.surf.api.core.util.SerializableError
import dev.slne.surf.core.api.transaction.currency.CurrencyScale
import dev.slne.surf.core.api.transaction.currency.CurrencyScale.Companion.maxValue
import java.math.BigDecimal

/**
 * The rule every booked amount follows, checked by the client before a request and again by the
 * microservice before it writes: an amount is positive (its direction is given by the operation,
 * never by the sign the caller passes), has at most [CurrencyScale.fractionDigits] fractional
 * digits and is at most [CurrencyScale.maxValue]. Invalid amounts are rejected, never rounded or
 * sign-corrected.
 */
object TransactionAmounts {
    /** The error code of an invalid amount in [SerializableError]s. */
    const val INVALID_AMOUNT = "INVALID_AMOUNT"

    /** Why [amount] cannot be booked in a currency of [scale]. */
    enum class Problem { NOT_POSITIVE, TOO_MANY_FRACTION_DIGITS, TOO_LARGE }

    /** The problem of the positive booking amount [amount] in [scale], or `null` if it is valid. */
    fun problem(amount: BigDecimal, scale: CurrencyScale): Problem? = when {
        amount.signum() <= 0 -> Problem.NOT_POSITIVE
        !scale.fits(amount) -> Problem.TOO_MANY_FRACTION_DIGITS
        amount > scale.maxValue() -> Problem.TOO_LARGE
        else -> null
    }

    /** [problem] as the error the transaction results carry. */
    fun error(amount: BigDecimal, scale: CurrencyScale, problem: Problem) = SerializableError(
        INVALID_AMOUNT,
        "Invalid amount ${amount.toPlainString()} (${problem.name.lowercase()}): amounts must be " +
                "positive, have at most ${scale.fractionDigits} fractional digits and be at most " +
                scale.maxValue().toPlainString()
    )

    /** The error for [amount] in [scale], or `null` if it is valid. */
    fun errorOrNull(amount: BigDecimal, scale: CurrencyScale): SerializableError? =
        problem(amount, scale)?.let { error(amount, scale, it) }
}
