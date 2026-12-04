package dev.slne.surf.core.core.client.util

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * Calls [block] until it succeeds, at most [attempts] times, waiting [initialDelay] after the
 * first failure and twice as long after each further one (at most [maxDelay]). Stops early, before
 * the next attempt, once [keepTrying] is `false` (for example because the player left).
 *
 * Returns the result of [block], or `null` if every attempt failed or [keepTrying] stopped it.
 * Each failure is passed to [onFailure] with its attempt number (starting at 1);
 * cancellation is never caught.
 */
suspend fun <T : Any> retryWithBackoff(
    attempts: Int = 5,
    initialDelay: Duration = 2.seconds,
    maxDelay: Duration = 30.seconds,
    keepTrying: () -> Boolean = { true },
    onFailure: (attempt: Int, error: Exception) -> Unit = { _, _ -> },
    block: suspend () -> T,
): T? {
    require(attempts >= 1) { "attempts must be at least 1, got $attempts" }

    var wait = initialDelay
    for (attempt in 1..attempts) {
        if (!keepTrying()) return null

        try {
            return block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            onFailure(attempt, e)
        }

        if (attempt < attempts) {
            delay(wait)
            wait = minOf(wait * 2, maxDelay)
        }
    }

    return null
}

/**
 * Whether failure number [attempt] of a retry that runs as long as a player stays is worth a log
 * line: the first three, then every tenth, so a long microservice outage does not flood the log.
 */
fun shouldLogRetryFailure(attempt: Int): Boolean = attempt <= 3 || attempt % 10 == 0
