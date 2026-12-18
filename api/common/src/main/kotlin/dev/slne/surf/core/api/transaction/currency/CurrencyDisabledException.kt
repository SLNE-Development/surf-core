package dev.slne.surf.core.api.transaction.currency

import java.io.Serial

/**
 * Thrown when a balance query targets a disabled currency without `ignoreDisabled = true`.
 *
 * @property currencyName the technical name of the disabled currency
 */
public class CurrencyDisabledException(
    public val currencyName: String
) : RuntimeException("Currency '$currencyName' is disabled") {

    public companion object {
        @Serial
        private const val serialVersionUID: Long = -3164032850176390542L
    }
}
