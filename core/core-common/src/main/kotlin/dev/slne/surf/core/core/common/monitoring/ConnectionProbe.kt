package dev.slne.surf.core.core.common.monitoring

import dev.slne.surf.monitoring.metrics.SurfMetrics
import io.micrometer.core.instrument.Tags
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Measures a backing service (Redis, the database) by running a cheap request every [interval]:
 * `surf_core_probe_latency_seconds{target}` is the duration of the last successful request,
 * `surf_core_probe_up{target}` is 1 while requests succeed and `surf_core_probe_failures_total{target}`
 * counts the failed ones. A request that takes longer than [timeout] fails.
 */
class ConnectionProbe(
    private val target: String,
    private val interval: Duration = 30.seconds,
    private val timeout: Duration = 5.seconds,
    private val request: suspend () -> Unit,
) {
    /** Shared by every probe of the same target, so the gauges survive a re-enable of the feature. */
    private class State {
        @Volatile
        var latencySeconds = Double.NaN

        @Volatile
        var up = Double.NaN
    }

    private val state = states.computeIfAbsent(target) { name ->
        State().also { state ->
            val tags = Tags.of("target", name)
            SurfMetrics.gauge("probe.latency.seconds", tags) { state.latencySeconds }
            SurfMetrics.gauge("probe.up", tags) { state.up }
        }
    }

    /** Runs one request now and records its outcome. */
    suspend fun probe() {
        val start = System.nanoTime()
        val ok = try {
            withTimeout(timeout) { request() }
            true
        } catch (_: TimeoutCancellationException) {
            false
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (ok) {
            state.latencySeconds = (System.nanoTime() - start) / 1_000_000_000.0
            state.up = 1.0
        } else {
            state.up = 0.0
            failures.increment(target)
        }
    }

    /** Probes every [interval] in [scope] until the scope or the returned job is cancelled. */
    fun start(scope: CoroutineScope): Job = scope.launch {
        while (isActive) {
            probe()
            delay(interval)
        }
    }

    private companion object {
        private val states = ConcurrentHashMap<String, State>()
        private val failures = SurfMetrics.counterFamily("probe.failures", "target")
    }
}
