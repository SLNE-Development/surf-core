package dev.slne.surf.monitoring.metrics

import dev.slne.surf.monitoring.MonitoringIdentity
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.FunctionCounter
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import io.micrometer.core.instrument.Tags
import io.micrometer.core.instrument.Timer
import io.micrometer.core.instrument.binder.jvm.ClassLoaderMetrics
import io.micrometer.core.instrument.binder.jvm.JvmCompilationMetrics
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics
import io.micrometer.core.instrument.binder.jvm.JvmHeapPressureMetrics
import io.micrometer.core.instrument.binder.jvm.JvmInfoMetrics
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics
import io.micrometer.core.instrument.binder.jvm.JvmThreadDeadlockMetrics
import io.micrometer.core.instrument.binder.jvm.JvmThreadMetrics
import io.micrometer.core.instrument.binder.system.DiskSpaceMetrics
import io.micrometer.core.instrument.binder.system.FileDescriptorMetrics
import io.micrometer.core.instrument.binder.system.ProcessorMetrics
import io.micrometer.core.instrument.binder.system.UptimeMetrics
import io.micrometer.core.instrument.composite.CompositeMeterRegistry
import io.micrometer.prometheusmetrics.PrometheusConfig
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry
import java.io.File
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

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
 *
 * For surf-core's own modules only. Other plugins use [dev.slne.surf.monitoring.api.SurfMonitoring]:
 * in the running surf-core jar Micrometer is relocated, so code compiled against the Micrometer
 * types of this object would not link (the published POM does not export Micrometer for that reason).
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
    private var heapPressure: JvmHeapPressureMetrics? = null

    /** Kept strongly: function counters only hold a weak reference to the object they read. */
    private val container = ContainerMetrics()

    /** Buckets of every timer: from 1 ms to 10 s, enough for RPC calls, ticks and queue waits. */
    val TIMER_BUCKETS: Array<Duration> = arrayOf(
        1, 5, 10, 25, 50, 100, 250, 500, 1_000, 2_500, 5_000, 10_000,
    ).map { Duration.ofMillis(it.toLong()) }.toTypedArray()

    /** Buckets of the tick timers: around the 50 ms a tick may take at 20 TPS. */
    val TICK_BUCKETS: Array<Duration> = arrayOf(
        5, 10, 20, 30, 40, 50, 75, 100, 250, 1_000,
    ).map { Duration.ofMillis(it.toLong()) }.toTypedArray()

    val isStarted: Boolean get() = prometheus != null

    /**
     * Creates the Prometheus registry with [identity] as common tags and binds the JVM, process and
     * container metrics.
     */
    @Synchronized
    fun start(identity: MonitoringIdentity): PrometheusMeterRegistry {
        prometheus?.let { return it }
        val prometheusRegistry = PrometheusMeterRegistry(PrometheusConfig.DEFAULT)
        prometheusRegistry.config().commonTags(commonTags(identity))

        ClassLoaderMetrics().bindTo(prometheusRegistry)
        JvmMemoryMetrics().bindTo(prometheusRegistry)
        gcMetrics = JvmGcMetrics().also { it.bindTo(prometheusRegistry) }
        heapPressure = runCatching { JvmHeapPressureMetrics().also { it.bindTo(prometheusRegistry) } }.getOrNull()
        JvmThreadMetrics().bindTo(prometheusRegistry)
        runCatching { JvmThreadDeadlockMetrics().bindTo(prometheusRegistry) }
        runCatching { JvmCompilationMetrics().bindTo(prometheusRegistry) }
        runCatching { JvmInfoMetrics().bindTo(prometheusRegistry) }
        ProcessorMetrics().bindTo(prometheusRegistry)
        UptimeMetrics().bindTo(prometheusRegistry)
        FileDescriptorMetrics().bindTo(prometheusRegistry)
        runCatching { DiskSpaceMetrics(File(".").absoluteFile).bindTo(prometheusRegistry) }

        (registry as CompositeMeterRegistry).add(prometheusRegistry)
        prometheus = prometheusRegistry

        gauge("build", Tags.of("version", identity.version)) { 1.0 }
        bindContainer()
        return prometheusRegistry
    }

    @Synchronized
    fun stop() {
        val prometheusRegistry = prometheus ?: return
        prometheus = null
        (registry as CompositeMeterRegistry).remove(prometheusRegistry)
        runCatching { gcMetrics?.close() }
        gcMetrics = null
        runCatching { heapPressure?.close() }
        heapPressure = null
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

    /**
     * Resident memory and the container's limits: `process.memory.rss.bytes`,
     * `container.memory.limit.bytes`, `container.memory.usage.bytes`, `container.cpu.limit.cores`
     * and the throttling counters. Only what this host has (Linux, a cgroup limit) is registered.
     */
    private fun bindContainer() {
        container.residentBytes() ?: return // not Linux: none of the files below exist either
        gauge("process.memory.rss.bytes") { container.residentBytes() }
        if (container.memoryLimitBytes() != null) gauge("container.memory.limit.bytes") { container.memoryLimitBytes() }
        if (container.memoryUsageBytes() != null) gauge("container.memory.usage.bytes") { container.memoryUsageBytes() }
        if (container.cpuLimitCores() != null) gauge("container.cpu.limit.cores") { container.cpuLimitCores() }
        if (container.cpuThrottledSeconds() != null) {
            FunctionCounter.builder("$prefix.container.cpu.throttled.seconds", container) { it.cpuThrottledSeconds() ?: 0.0 }
                .register(registry)
        }
        if (container.cpuThrottledPeriods() != null) {
            FunctionCounter.builder("$prefix.container.cpu.throttled.periods", container) { it.cpuThrottledPeriods() ?: 0.0 }
                .register(registry)
        }
    }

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

    fun timer(name: String, tags: Tags = Tags.empty(), buckets: Array<Duration> = TIMER_BUCKETS): Timer =
        Timer.builder("$prefix.$name")
            .tags(tags)
            .serviceLevelObjectives(*buckets)
            .register(registry)

    /**
     * Counters of [name] that differ in the value of one tag [key], cached per value: for events
     * that fire often (entity spawns, commands), where looking the meter up on every call would cost
     * more than counting.
     */
    class CounterFamily internal constructor(private val name: String, private val key: String) {
        private val counters = ConcurrentHashMap<String, Counter>()

        fun increment(value: String, amount: Double = 1.0) {
            // Re-resolved while monitoring is off, so the counters bind to the registry once it starts.
            val counter = if (isStarted) counters.computeIfAbsent(value) { counter(name, Tags.of(key, it)) } else return
            counter.increment(amount)
        }
    }

    fun counterFamily(name: String, key: String) = CounterFamily(name, key)

    /**
     * Gauges of [name] that differ in the value of one tag [key], set as a whole by [update]: a
     * distribution read from time to time (players per client version, per brand). A value that
     * disappears reads 0 until it comes back; there are few distinct values, so the series stay.
     */
    class GaugeFamily internal constructor(private val name: String, private val key: String) {
        private val values = ConcurrentHashMap<String, Double>()

        fun update(current: Map<String, Number>) {
            for (gone in values.keys - current.keys) values[gone] = 0.0
            for ((value, number) in current) {
                if (values.put(value, number.toDouble()) == null) gauge(name, Tags.of(key, value)) { values[value] }
            }
        }
    }

    fun gaugeFamily(name: String, key: String) = GaugeFamily(name, key)

    // ---- server --------------------------------------------------------------------------------

    /** What the server runs: [software] (`paper`, `folia`, `velocity`, …) and its [version]. */
    fun serverInfo(software: String, version: String) =
        gauge("server.info", Tags.of("software", software, "version", version)) { 1 }

    /**
     * Every enabled plugin with its version, one series each (`surf_core_server_plugin_info`).
     * Read once at start; a server has tens of plugins, not thousands.
     */
    fun pluginInfo(plugins: Map<String, String>) =
        plugins.forEach { (name, version) -> gauge("server.plugin.info", Tags.of("plugin", name, "version", version)) { 1 } }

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

    private val commands = counterFamily("player.commands", "kind")
    private val kicks = counterFamily("player.kicks", "cause")

    /** A player ran a command ([kind]: `player`, or `console` for the server console). */
    fun commandRan(kind: String = "player") = commands.increment(kind)

    /** A player was kicked; [cause] is a lower-case enum constant (`timeout`, `plugin`, …), never the message. */
    fun playerKicked(cause: String) = kicks.increment(cause)

    fun playerDied() = counter("player.deaths").increment()

    /**
     * Server-wide gauges every platform has: the player slots, the enabled plugins and the
     * latency of the online players (average, median and maximum in milliseconds, unknown pings
     * skipped). A platform without slots or plugins passes `null`.
     */
    fun serverBasics(maxPlayers: (() -> Number)?, plugins: (() -> Number)?, pings: () -> List<Number>) {
        maxPlayers?.let { gauge("players.max", value = it) }
        plugins?.let { gauge("server.plugins", value = it) }
        fun known() = pings().map { it.toDouble() }.filter { it >= 0 }.sorted()
        gauge("player.ping.milliseconds", Tags.of("stat", "avg")) { known().takeIf { it.isNotEmpty() }?.average() }
        gauge("player.ping.milliseconds", Tags.of("stat", "p50")) { known().takeIf { it.isNotEmpty() }?.let { it[(it.size - 1) / 2] } }
        gauge("player.ping.milliseconds", Tags.of("stat", "max")) { known().lastOrNull() }
    }

    // ---- errors and log shipping ---------------------------------------------------------------

    /** An error was captured by the error reporter (not a duplicate). */
    fun errorCaptured(plugin: String, capture: String) =
        counter("errors.captured", Tags.of("plugin", plugin, "capture", capture)).increment()

    fun logLinesShipped(count: Int) = counter("log.lines.shipped").increment(count.toDouble())
    fun logLinesDropped(count: Int) = counter("log.lines.dropped").increment(count.toDouble())
    fun logPushFailed() = counter("log.push.failures").increment()
}
