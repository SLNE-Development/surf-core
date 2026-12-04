package dev.slne.surf.core.core.client.transaction.command

import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** How long the `/pay` confirmation dialog waits for an answer. */
val PAY_CONFIRMATION_TIMEOUT: Duration = 2.minutes

/**
 * Bridges a confirmation dialog to a coroutine: [show] displays it and calls the given callback
 * with the answer (later answers are ignored). Returns `false` when nobody answers within
 * [timeout] (the player left, the dialog was replaced); then, and when the wait is cancelled,
 * [close] closes the dialog.
 */
suspend fun awaitConfirmation(
    timeout: Duration = PAY_CONFIRMATION_TIMEOUT,
    close: () -> Unit,
    show: (answer: (Boolean) -> Unit) -> Unit
): Boolean {
    val answer = try {
        withTimeoutOrNull(timeout) {
            suspendCancellableCoroutine<Boolean> { continuation ->
                val answered = AtomicBoolean()
                show { confirmed ->
                    // Resuming a continuation the timeout cancelled is a no-op.
                    if (answered.compareAndSet(false, true)) continuation.resume(confirmed)
                }
            }
        }
    } catch (cause: CancellationException) {
        close()
        throw cause
    }

    if (answer == null) close()
    return answer ?: false
}

/**
 * Runs the payment after the confirmation dialog and hands its outcome to [show]. The dialog
 * still waits for a response, so it is closed unless [show] replaced it with a notice, also when
 * the payment throws.
 */
suspend fun completePayment(
    close: () -> Unit,
    show: (PayOutcome) -> Unit,
    pay: suspend () -> PayOutcome
) {
    var settled = false
    try {
        val outcome = pay()
        if (outcome is PayOutcome.Chat) close()
        settled = true
        show(outcome)
    } finally {
        if (!settled) close()
    }
}
