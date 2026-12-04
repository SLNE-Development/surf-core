package dev.slne.surf.core.core.client.transaction

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.command.isServiceUnavailable
import java.util.*
import kotlinx.coroutines.CancellationException

private val log = logger()

/**
 * Sends a transaction [request] whose [transactionIdentifiers] the caller cannot see. When its
 * answer is lost (request timeout, lost connection; see [isServiceUnavailable]) the request may
 * still be carried out, so the failure is replaced by [indeterminate], which carries the
 * identifiers for reconciliation. Cancellation is logged with the identifiers and rethrown; other
 * failures pass unchanged.
 */
internal suspend fun <T> sendKeepingIdentifiers(
    transactionIdentifiers: Set<UUID>,
    request: suspend () -> T,
    indeterminate: (Throwable) -> Throwable
): T = try {
    request()
} catch (cause: CancellationException) {
    log.atWarning().log(
        "Cancelled while waiting for transaction request %s; its outcome is unknown",
        transactionIdentifiers.joinToString()
    )
    throw cause
} catch (cause: Exception) {
    if (!cause.isServiceUnavailable()) throw cause
    throw indeterminate(cause)
}
