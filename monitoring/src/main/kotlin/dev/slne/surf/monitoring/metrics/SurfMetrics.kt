package dev.slne.surf.monitoring.metrics

import dev.slne.surf.monitoring.MonitoringIdentity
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

/**
 * The metrics of this process (docs/monitoring.md): one registry, exported in the Prometheus text
 * format by [MetricsHttpServer]. Every series carries the common tags `network`, `platform`,
 * `server` and `category` of the [MonitoringIdentity].
 *
 * Meters are registered on [registry], a composite: before [start] (or with monitoring switched
 * off) it has no children and every call is a cheap no-op, so code calls these functions
 * unconditionally.
 *
 * Names follow Micrometer's dot notation below [prefix] (surf-core: `surf.core` → `surf_core_…`
 * in Prometheus); counters get `_total`, timers `_seconds_*`. Keep tag values low-cardinality (no
 * player names, no uuids).
 */
object SurfMetrics {
    /** Prefix of every meter defined through this object; the host sets it before [start]. */
    @Volatile
    var prefix: String = "surf"

    /** Where every meter is registered. */
    val registry: MeterRegistry = CompositeMeterRegistry()

    @Volatile
    private var prometheus: PrometheusMeterRegistry? = null
    private var gcMetrics: JvmGcMetrics? = null

    /** Buckets of every timer: from 1 ms to 10 s, enough for RPC calls, ticks and queue waits. */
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

        gauge("build", Tags.of("version", identity.version)) { 1.0 }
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
        Counter.builder("$prefix.$name").tags(tags).register(registry)

    /** A gauge reading [value] on every scrape. A second registration of the same name and tags keeps the first. */
    fun gauge(name: String, tags: Tags = Tags.empty(), value: () -> Number?) {
        Gauge.builder("$prefix.$name") { runCatching { value()?.toDouble() }.getOrNull() ?: Double.NaN }
            .tags(tags)
            .strongReference(true)
            .register(registry)
    }

    fun timer(name: String, tags: Tags = Tags.empty()): Timer =
        Timer.builder("$prefix.$name")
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

    /** A login attempt ended with [result] (`allowed` or a lower-case reason such as `kick_banned`). */
    fun playerLogin(result: String) = counter("player.logins", Tags.of("result", result)).increment()

    /** A server-list ping (the multiplayer screen) was answered. */
    fun serverListPinged() = counter("server.list.pings").increment()

    /**
     * Server-wide gauges every platform has: the player slots, the enabled plugins and the
     * latency of the online players (average and maximum in milliseconds, unknown pings skipped).
     */
    fun serverBasics(maxPlayers: () -> Number, plugins: () -> Number, pings: () -> List<Number>) {
        gauge("players.max", value = maxPlayers)
        gauge("server.plugins", value = plugins)
        gauge("player.ping.milliseconds", Tags.of("stat", "avg")) {
            pings().map { it.toDouble() }.filter { it >= 0 }.takeIf { it.isNotEmpty() }?.average()
        }
        gauge("player.ping.milliseconds", Tags.of("stat", "max")) {
            pings().map { it.toDouble() }.filter { it >= 0 }.maxOrNull()
        }
    }

    // ---- errors and log shipping ---------------------------------------------------------------

    /** An error was captured by the error reporter (not a duplicate). */
    fun errorCaptured(plugin: String, capture: String) =
        counter("errors.captured", Tags.of("plugin", plugin, "capture", capture)).increment()

    fun logLinesShipped(count: Int) = counter("log.lines.shipped").increment(count.toDouble())
    fun logLinesDropped(count: Int) = counter("log.lines.dropped").increment(count.toDouble())
    fun logPushFailed() = counter("log.push.failures").increment()
}
