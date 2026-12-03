package dev.slne.surf.core.core.client.chat.ai

import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration

/**
 * Stops calling a failing remote service for a while: after [failureThreshold] failures in a row
 * it is open for [openFor], during which [allowsRequest] is `false`; a success resets the count.
 *
 * @param now the clock, in milliseconds
 */
class CircuitBreaker(
    private val failureThreshold: Int,
    private val openFor: Duration,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val failures = AtomicInteger()

    @Volatile
    private var openUntil = 0L

    /** Whether a request may be sent now. */
    fun allowsRequest(): Boolean = now() >= openUntil

    fun recordSuccess() {
        failures.set(0)
    }

    fun recordFailure() {
        if (failures.incrementAndGet() >= failureThreshold) {
            failures.set(0)
            openUntil = now() + openFor.inWholeMilliseconds
        }
    }
}
