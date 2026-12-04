package dev.slne.surf.core.core.client.chat.ai

import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/**
 * The retry policy of the moderation request. It reproduces what the openai-java SDK did before
 * surf-core called the endpoint directly: up to [MAX_RETRIES] retries on HTTP 408, 409, 429 and
 * 5xx and on connection failures and timeouts ([IOException]), waiting `0.5 s * 2^n` (at most
 * 8 s, minus up to 25 % jitter) or the server's `retry-after-ms` / `Retry-After` when that is
 * between 0 and 60 s.
 */
internal object OpenAiRetry {
    const val MAX_RETRIES = 2

    private val MAX_RETRY_AFTER = 60.seconds

    /** Whether a reply with [status] is worth sending again. */
    fun isRetryable(status: Int): Boolean = status == 408 || status == 409 || status == 429 || status >= 500

    /**
     * How long to wait before retry number [retry] (0 for the first retry). [retryAfterMs] and
     * [retryAfter] are the reply's `retry-after-ms` and `Retry-After` headers, if any.
     */
    fun delayBefore(
        retry: Int,
        retryAfterMs: String? = null,
        retryAfter: String? = null,
        random: Random = Random,
    ): Duration {
        serverDelay(retryAfterMs, retryAfter)?.let { return it }

        val backoff = minOf(0.5 * (1 shl retry.coerceIn(0, 10)), 8.0)
        val jitter = 1.0 - 0.25 * random.nextDouble()
        return (backoff * jitter * 1000).toLong().milliseconds
    }

    private fun serverDelay(retryAfterMs: String?, retryAfter: String?): Duration? {
        val delay = retryAfterMs?.trim()?.toDoubleOrNull()?.milliseconds
            ?: retryAfter?.trim()?.let { header ->
                header.toDoubleOrNull()?.seconds ?: runCatching {
                    val date = ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME)
                    (date.toInstant().toEpochMilli() - System.currentTimeMillis()).milliseconds
                }.getOrNull()
            }
        return delay?.takeIf { it > Duration.ZERO && it <= MAX_RETRY_AFTER }
    }

    /**
     * Calls [send] until it answers with a status that is not [retryable][isRetryable] or the
     * retries are used up, and returns that last reply. An [IOException] from [send] is retried
     * the same way and rethrown once the retries are used up. [onRetry] is told about each retry.
     */
    suspend fun <R> send(
        status: (R) -> Int,
        retryAfterMs: (R) -> String?,
        retryAfter: (R) -> String?,
        maxRetries: Int = MAX_RETRIES,
        sleep: suspend (Duration) -> Unit = { delay(it) },
        onRetry: (retry: Int, reason: String, wait: Duration) -> Unit = { _, _, _ -> },
        send: suspend () -> R,
    ): R {
        var retry = 0
        while (true) {
            val reply = try {
                send()
            } catch (e: IOException) {
                if (retry >= maxRetries) throw e
                val wait = delayBefore(retry)
                onRetry(retry + 1, e.toString(), wait)
                sleep(wait)
                retry++
                continue
            }

            val code = status(reply)
            if (!isRetryable(code) || retry >= maxRetries) return reply
            val wait = delayBefore(retry, retryAfterMs(reply), retryAfter(reply))
            onRetry(retry + 1, "HTTP $code", wait)
            sleep(wait)
            retry++
        }
    }
}
