package dev.slne.surf.core.core.common.queue.queue.tick

import java.lang.AutoCloseable
import java.util.concurrent.Executors
import dev.slne.surf.core.core.common.error.SurfErrorReporter
import kotlinx.coroutines.*

class QueueScheduler(workerCount: Int) : AutoCloseable {
    init {
        require(workerCount > 0) { "Worker count must be greater than 0" }
    }

    private val dispatchers = Array(workerCount) { index ->
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "surf-queue-worker-$index")
        }.asCoroutineDispatcher()
    }

    fun dispatcherFor(serverName: String): CoroutineDispatcher {
        val index = (serverName.hashCode() and Int.MAX_VALUE) % dispatchers.size
        return dispatchers[index]
    }

    // Failures are reported (error reporting) and logged with their code.
    fun scopeFor(serverName: String): CoroutineScope = CoroutineScope(
        SupervisorJob() + dispatcherFor(serverName) + CoroutineName("QueueScheduler-$serverName") +
            SurfErrorReporter.coroutineHandler("queue")
    )

    fun createServiceScope(): CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineName("QueueService") +
            SurfErrorReporter.coroutineHandler("queue")
    )

    override fun close() {
        dispatchers.forEach { it.close() }
    }
}