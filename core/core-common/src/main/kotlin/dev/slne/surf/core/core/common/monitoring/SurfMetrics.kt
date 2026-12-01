package dev.slne.surf.core.core.common.monitoring

import dev.slne.surf.core.core.common.error.SurfErrorReporter
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Tags
import io.micrometer.core.instrument.Timer
import io.micrometer.core.instrument.binder.jvm.ClassLoaderMetrics
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics
import io.micrometer.core.instrument.binder.system.FileDescriptorMetrics
import io.micrometer.core.instrument.binder.system.ProcessorMetrics
import io.micrometer.core.instrument.binder.system.UptimeMetrics
import io.micrometer.core.instrument.composite.CompositeMeterRegistry
import io.micrometer.prometheusmetrics.PrometheusConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * surf-core's metrics (docs/monitoring.md): one registry per process, exported in the Prometheus
 * text format by [MetricsHttpServer]. Every series carries the common tags `network`, `platform`,
 * `server` and `category`.
 *
 * Meters are registered on [registry], a composite: before [start] (or with monitoring switched
 * off) it has no children and every call is a cheap no-op, so feature code calls these functions
 * unconditionally.
 *
 * Names follow Micrometer's dot notation and become `surf_core_…` in Prometheus; counters get
 * `_total`, timers `_seconds_*`. Keep tag values low-cardinality (no player names, no uuids).
 */
object SurfMetrics {
    const val PREFIX = "surf.core"

    /** Where every surf-core meter is registered. */
    val registry: MeterRegistry = CompositeMeterRegistry()

    @Volatile
    private var prometheus: PrometheusMeterRegistry? = null
    private var gcMetrics: JvmGcMetrics? = null

    private val featureStates = ConcurrentHashMap<String, AtomicInteger>()

    /** Buckets of every surf-core timer: from 1 ms to 10 s, enough for RPC and queue waits. */
    val TIMER_BUCKETS: Array<Duration> = arrayOf(
        1, 5, 10, 25, 50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000,
    ).map { Duration.ofMillis(it.toLong()) }.toTypedArray()

    val isStarted: Boolean get() = prometheus != null

    /** Creates the Prometheus registry with [identity] as common tags and binds the JVM metrics. */
    @Synchronized
    fun start(identity: MonitoringIdentity): PrometheusMeterRegistry {
        prometheus?.let { return it }
        val prometheusRegistry = PrometheusMeterRegistry(PrometheusConfig.DEFAULT)
        prometheusRegistry.config().commonTags(commonTags(identity))

        ClassLoaderMetrics().bindTo(prometheusRegistry)
        JvmMemoryMetrics().bindTo(prometheusRegistry)
        gcMetrics = JvmGcMetrics().also { it.bindTo(prometheusRegistry) }
        JvmThreadMetrics().bindTo(prometheusRegistry)
        ProcessorMetrics().bindTo(prometheusRegistry)
        UptimeMetrics().bindTo(prometheusRegistry)
        FileDescriptorMetrics().bindTo(prometheusRegistry)

        (registry as CompositeMeterRegistry).add(prometheusRegistry)
        prometheus = prometheusRegistry

        gauge("build", Tags.of("version", SurfErrorReporter.version)) { 1.0 }
        return prometheusRegistry
    }

    @Synchronized
    fun stop() {
        val prometheusRegistry = prometheus ?: return
        prometheus = null
        (registry as CompositeMeterRegistry).remove(prometheusRegistry)
        runCatching { gcMetrics?.close() }
        gcMetrics = null
        prometheusRegistry.close()
    }

    /** The metrics in the Prometheus text format; empty before [start]. */
    fun scrape(): String = prometheus?.scrape().orEmpty()

    fun commonTags(identity: MonitoringIdentity): Tags = Tags.of(
        "network", identity.network,
        "platform", identity.platform,
        "server", identity.server,
        "category", identity.category,
    )

    // ---- helpers -------------------------------------------------------------------------------

    fun counter(name: String, tags: Tags = Tags.empty()): Counter =
        Counter.builder("$PREFIX.$name").tags(tags).register(registry)

    /** A gauge reading [value] on every scrape. A second registration of the same name and tags keeps the first. */
    fun gauge(name: String, tags: Tags = Tags.empty(), value: () -> Number?) {
        Gauge.builder("$PREFIX.$name") { runCatching { value()?.toDouble() }.getOrNull() ?: Double.NaN }
            .tags(tags)
            .strongReference(true)
            .register(registry)
    }

    fun timer(name: String, tags: Tags = Tags.empty()): Timer =
        Timer.builder("$PREFIX.$name")
            .tags(tags)
            .serviceLevelObjectives(*TIMER_BUCKETS)
            .register(registry)

    // ---- players -------------------------------------------------------------------------------

    /** Players online on this server (on a proxy: connected through it). */
    fun playersOnline(count: () -> Number) = gauge("players.online", value = count)

    fun playerJoined() = counter("player.joins").increment()
    fun playerQuit() = counter("player.quits").increment()

    /** A join was refused by the join requirement [requirement] (its id). */
    fun joinDenied(requirement: String) = counter("join.denials", Tags.of("requirement", requirement)).increment()

    // ---- surf-core internals -------------------------------------------------------------------

    /** An error was captured by the error reporter (not a duplicate). */
    fun errorCaptured(plugin: String, capture: String) =
        counter("errors.captured", Tags.of("plugin", plugin, "capture", capture)).increment()

    fun changeEvent(type: String) = counter("change.events", Tags.of("type", type)).increment()
    fun configReloaded(feature: String) = counter("config.reloads", Tags.of("feature", feature)).increment()
    fun translationsReloaded() = counter("translation.reloads").increment()

    /** Which features run on this server (1) and which are switched off (0). */
    fun featureStates(enabled: Collection<String>, disabled: Collection<String>) {
        fun set(feature: String, on: Boolean) {
            val state = featureStates.computeIfAbsent(feature) { name ->
                AtomicInteger().also { holder -> gauge("feature.enabled", Tags.of("feature", name)) { holder.get() } }
            }
            state.set(if (on) 1 else 0)
        }
        enabled.forEach { set(it, true) }
        disabled.forEach { set(it, false) }
    }

    // ---- log shipping --------------------------------------------------------------------------

    fun logLinesShipped(count: Int) = counter("log.lines.shipped").increment(count.toDouble())
    fun logLinesDropped(count: Int) = counter("log.lines.dropped").increment(count.toDouble())
    fun logPushFailed() = counter("log.push.failures").increment()
}
