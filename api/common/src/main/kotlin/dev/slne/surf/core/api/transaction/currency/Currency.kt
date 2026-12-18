package dev.slne.surf.core.api.transaction.currency

import dev.slne.surf.api.core.messages.Colors
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ComponentLike
import net.kyori.adventure.text.format.TextColor
import org.jetbrains.annotations.ApiStatus
import java.math.BigDecimal

/**
 * Represents a currency that can be used within the transaction system.
 *
 * A [Currency] defines how monetary values are identified, displayed, formatted,
 * and validated. It also implements [ComponentLike], allowing it to be directly
 * rendered as a text component (defaults to [displayName]).
 *
 * Currencies are registered network-wide and looked up through
 * [dev.slne.surf.core.api.transaction.SurfTransactionApi] (`findCurrency`, `defaultCurrency`,
 * `currencies`); they are never created by plugins.
 */
@ApiStatus.NonExtendable
public interface Currency : ComponentLike {
    /**
     * The unique technical name of this currency.
     *
     * This value is used for identification and lookup and must not exceed
     * [CURRENCY_NAME_MAX_LENGTH] characters.
     */
    public val name: String

    /**
     * The human-readable display name of this currency.
     *
     * This component is used when the currency itself is rendered as text.
     */
    public val displayName: Component

    /**
     * Whether this currency is the default currency of the system.
     *
     * The default currency is `SurfTransactionApi.defaultCurrency`.
     */
    public val defaultCurrency: Boolean

    /**
     * Whether this currency is enabled.
     *
     * Operations on a disabled currency fail unless the caller passes `ignoreDisabled = true`.
     * The default currency is always enabled.
     */
    public val enabled: Boolean

    /**
     * Whether amounts of this currency may be transferred between accounts.
     *
     * When `false`, every transfer (`transfer`, `beginTransfer`, `withPendingTransfer`, ... and
     * therefore `/pay`) fails with [dev.slne.surf.core.api.transaction.TransactionResult.TransfersLocked]
     * or [dev.slne.surf.core.api.transaction.PendingTransactionResult.TransfersLocked].
     * Deposits and withdrawals are not affected. Premium currencies that are only bought with real
     * money and spent on the server are typically locked.
     */
    public val transferable: Boolean
        get() = true

    /**
     * The textual symbol of this currency (e.g. "$", "€", "¥").
     *
     * This value must not exceed [CURRENCY_SYMBOL_MAX_LENGTH] characters.
     */
    public val symbol: String

    /**
     * The formatted component representation of the currency symbol.
     *
     * This component is typically used when formatting amounts.
     */
    public val symbolDisplay: Component

    /**
     * The scale configuration of this currency.
     *
     * The scale defines how many fractional digits are supported and how
     * values are rounded or normalized.
     */
    public val scale: CurrencyScale

    /**
     * The minimum balance of an account in this currency (usually zero).
     *
     * A booking that takes money from an account is rejected when it would leave the available
     * balance below this value, unless its minimum check is ignored. It does not limit the amount
     * of a single transaction.
     */
    public val minimumAmount: BigDecimal

    /**
     * Formats the given [amount] as a currency component.
     *
     * The amount is scaled according to [scale] and rendered together with
     * the currency symbol.
     *
     * @param amount the monetary value to format
     * @param color the text color applied to the numeric value
     * @return a formatted currency component
     */
    public fun format(amount: BigDecimal, color: TextColor): Component

    /** [format] with the default value color. */
    public fun format(amount: BigDecimal): Component = format(amount, Colors.VARIABLE_VALUE)

    /**
     * Formats the given [amount] as a currency component.
     *
     * This is a convenience overload that converts the value to [BigDecimal]
     * before formatting.
     *
     * @param amount the monetary value to format
     * @param color the text color applied to the numeric value
     * @return a formatted currency component
     */
    public fun format(amount: Double, color: TextColor): Component =
        format(amount.toBigDecimal(), color)

    /** [format] with the default value color. */
    public fun format(amount: Double): Component = format(amount.toBigDecimal(), Colors.VARIABLE_VALUE)

    override fun asComponent(): Component = displayName

    public companion object {
        /**
         * The maximum allowed length of a currency name.
         */
        public const val CURRENCY_NAME_MAX_LENGTH: Int = 16

        /**
         * The maximum allowed length of a currency symbol.
         */
        public const val CURRENCY_SYMBOL_MAX_LENGTH: Int = 16
    }
}