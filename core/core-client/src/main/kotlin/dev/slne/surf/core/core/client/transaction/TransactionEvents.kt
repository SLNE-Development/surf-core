package dev.slne.surf.core.core.client.transaction

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.redis.event.RedisEvent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Publishes the notification events that follow a committed change (payment and admin
 * notifications, currency changes) in the background. Once the microservice has committed, a
 * failing or slow Redis must not turn the outcome into an error (the sender would repeat a booking
 * that already happened), and a cancelled command must not take the notification with it.
 */
object TransactionEvents {
    private val log = logger()

    private val scope = CoroutineScope(
        Dispatchers.IO + SupervisorJob() + CoroutineName("surf-core-transaction-events") +
                SurfErrorReporter.coroutineHandler("transaction")
    )

    /** Publishes [event] best-effort; a failure is only logged, naming [description]. */
    fun publish(event: RedisEvent, description: String) {
        scope.launch {
            try {
                SurfCoreClient.redisApi.publishEvent(event).await()
            } catch (cause: CancellationException) {
                throw cause
            } catch (cause: Exception) {
                log.atWarning().withCause(cause).log("Could not publish %s", description)
            }
        }
    }

    fun dispose() {
        scope.cancel("Disposing the transaction event publisher")
    }
}
