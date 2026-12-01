package dev.slne.surf.monitoring.api

import dev.slne.surf.monitoring.MonitoringRuntime
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.monitoring.metrics.SurfMetrics
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.Tag
import io.micrometer.core.instrument.Timer
import java.time.Duration
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.function.Supplier
import java.util.logging.Logger

/**
 * Metrics and events for any plugin on a monitored server (docs/monitoring.md, "Using it from
 * your plugin"). Metrics land in the server's `/metrics` as `surf_<plugin>_<name>` with the
 * server's common tags (`network`, `platform`, `server`, `category`) and `plugin`; events are log
 * lines in Loki with their fields as structured metadata.
 *
 * ```
 * private val monitoring = SurfMonitoring.plugin("surf-fingerprint")
 * private val checks = monitoring.counter("checks", "result", "success")
 * checks.increment()
 * monitoring.event("fingerprint.checked", mapOf("result" to "success", "player" to uuid))
 * ```
 *
 * Unlike surf-core's feature APIs this never throws, also not while monitoring is switched off or
 * not installed: every call then does nothing.
 */
object SurfMonitoring {
    private val handles = ConcurrentHashMap<String, PluginMonitoring>()

    /** The monitoring handle of [plugin] (its name as the server knows it, e.g. `surf-fingerprint-paper`). */
    @JvmStatic
    fun plugin(plugin: String): PluginMonitoring = handles.computeIfAbsent(plugin.ifBlank { "unknown" }, ::PluginMonitoring)

    /** The handle of the calling plugin, found by its class loader; prefer [plugin] in hot paths. */
    @JvmStatic
    fun caller(): PluginMonitoring = plugin(callingPlugin())

    /** A counter of the calling plugin, see [PluginMonitoring.counter]. */
    @JvmStatic
    fun counter(name: String, vararg tags: String): SurfCounter = caller().counter(name, *tags)

    /** A timer of the calling plugin, see [PluginMonitoring.timer]. */
    @JvmStatic
    fun timer(name: String, vararg tags: String): SurfTimer = caller().timer(name, *tags)

    /** A gauge of the calling plugin, see [PluginMonitoring.gauge]. */
    @JvmStatic
    fun gauge(name: String, value: Supplier<Number?>, vararg tags: String) = caller().gauge(name, value, *tags)

    /** An event of the calling plugin, see [PluginMonitoring.event]. */
    @JvmStatic
    fun event(name: String, fields: Map<String, Any?> = emptyMap()) = caller().event(name, fields)

    private fun callingPlugin(): String = runCatching {
        StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).walk { frames ->
            frames.map { it.declaringClass }
                .filter { !it.name.startsWith(OWN_PACKAGE) }
                .findFirst()
                .orElse(null)
        }?.let { SurfErrorReporter.ownerOf(it.name) }
    }.getOrNull() ?: "unknown"

    private val OWN_PACKAGE = SurfMonitoring::class.java.packageName.substringBeforeLast('.') + "."
}

/**
 * The metrics and events of one plugin. Obtain it once with [SurfMonitoring.plugin] and keep it,
 * like the meters it creates.
 */
class PluginMonitoring internal constructor(val plugin: String) {
    /** The Prometheus prefix of this plugin's metrics, `surf_<slug>_`, see [slugOf]. */
    val slug: String = slugOf(plugin)

    private val meters = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var warned = false

    /**
     * A counter `surf_<slug>_<name>_total` with [tags] (`key, value, key, value, …`). Keep the
     * values low-cardinality: no player names or uuids (put those into an [event]).
     */
    fun counter(name: String, vararg tags: String): SurfCounter = guard(name, tags, NoopCounter) { meterName, meterTags ->
        val counter = Counter.builder(meterName).tags(meterTags).register(SurfMetrics.registry)
        object : SurfCounter {
            override fun increment(amount: Double) = runCatching { counter.increment(amount) }.let { }
        }
    }

    /** A timer `surf_<slug>_<name>_seconds` (count, sum, max and buckets from 1 ms to 10 s). */
    fun timer(name: String, vararg tags: String): SurfTimer = guard(name, tags, NoopTimer) { meterName, meterTags ->
        val timer = Timer.builder(meterName).tags(meterTags)
            .serviceLevelObjectives(*SurfMetrics.TIMER_BUCKETS)
            .register(SurfMetrics.registry)
        object : SurfTimer {
            override fun record(amount: Long, unit: TimeUnit) = runCatching { timer.record(amount, unit) }.let { }
        }
    }

    /** A gauge `surf_<slug>_<name>` reading [value] on every scrape (`null` = no value). */
    fun gauge(name: String, value: Supplier<Number?>, vararg tags: String) {
        guard(name, tags, Unit) { meterName, meterTags ->
            Gauge.builder(meterName) { runCatching { value.get()?.toDouble() }.getOrNull() ?: Double.NaN }
                .tags(meterTags)
                .strongReference(true)
                .register(SurfMetrics.registry)
        }
    }

    /** [gauge] for Kotlin lambdas. */
    fun gauge(name: String, vararg tags: String, value: () -> Number?) = gauge(name, Supplier { value() }, *tags)

    /**
     * An event: one INFO log line `<name> key=value …` in Loki with `plugin`, `event` and every
     * field as structured metadata (names sanitized: `fingerprint.result` → `fingerprint_result`).
     * High-cardinality values such as player uuids belong here, not into metric tags.
     */
    fun event(name: String, fields: Map<String, Any?> = emptyMap()) {
        try {
            val values = LinkedHashMap<String, String>()
            for ((key, value) in fields) {
                if (values.size >= MAX_EVENT_FIELDS) break
                if (value != null) values[key] = value.toString()
            }
            MonitoringRuntime.event(plugin, name, values)
        } catch (_: Throwable) {
            // Monitoring never fails its caller.
        }
    }

    private fun <T> guard(
        name: String,
        tags: Array<out String>,
        fallback: T,
        create: (String, List<Tag>) -> T,
    ): T = try {
        val meterName = "surf.$slug.${nameOf(name)}"
        val meterTags = tagsOf(tags)
        val id = meterName + meterTags.joinToString(",", "{", "}") { "${it.key}=${it.value}" }
        if (id !in meters && meters.size >= MAX_METERS) {
            if (!warned) {
                warned = true
                log.warning("Plugin $plugin created more than $MAX_METERS metrics; further ones are ignored (check the tag values)")
            }
            fallback
        } else {
            meters += id
            create(meterName, meterTags)
        }
    } catch (_: Throwable) {
        fallback
    }

    private fun tagsOf(tags: Array<out String>): List<Tag> {
        val out = ArrayList<Tag>(tags.size / 2 + 1)
        var index = 0
        while (index + 1 < tags.size) {
            val key = nameOf(tags[index]).replace('.', '_')
            if (key.isNotEmpty() && key !in RESERVED_TAGS) out += Tag.of(key, tags[index + 1])
            index += 2
        }
        out += Tag.of("plugin", plugin)
        return out
    }

    companion object {
        /** Distinct meters (name and tag values) one plugin may create. */
        const val MAX_METERS = 500
        const val MAX_EVENT_FIELDS = 32

        private val log = Logger.getLogger("surf-monitoring")
        private val RESERVED_TAGS = setOf("plugin", "network", "platform", "server", "category")
        private val PLATFORM_SUFFIX = Regex("_(paper|velocity|minestom|bukkit|spigot)$")
        private val INVALID = Regex("[^a-z0-9]+")
        private val INVALID_NAME = Regex("[^a-z0-9_.]+")

        /**
         * The metric prefix of [plugin]: lower case, `[a-z0-9_]`, without a leading `surf` and a
         * trailing platform (`surf-fingerprint-paper` → `fingerprint`).
         */
        fun slugOf(plugin: String): String {
            var slug = plugin.lowercase(Locale.ROOT).replace(INVALID, "_").trim('_')
            slug = slug.removePrefix("surf_").replace(PLATFORM_SUFFIX, "")
            return slug.ifEmpty { "plugin" }
        }

        private fun nameOf(name: String): String =
            name.lowercase(Locale.ROOT).replace(INVALID_NAME, "_").trim('_', '.').ifEmpty { "unnamed" }
    }
}

/** A counter of [PluginMonitoring.counter]. Never throws. */
interface SurfCounter {
    fun increment(amount: Double)
    fun increment() = increment(1.0)
}

/** A timer of [PluginMonitoring.timer]. Never throws. */
interface SurfTimer {
    fun record(amount: Long, unit: TimeUnit)
    fun record(duration: Duration) = record(duration.toNanos(), TimeUnit.NANOSECONDS)
}

/** Times [block] with this timer (also when it throws) and returns its result. */
inline fun <T> SurfTimer.time(block: () -> T): T {
    val start = System.nanoTime()
    try {
        return block()
    } finally {
        record(System.nanoTime() - start, TimeUnit.NANOSECONDS)
    }
}

private object NoopCounter : SurfCounter {
    override fun increment(amount: Double) = Unit
}

private object NoopTimer : SurfTimer {
    override fun record(amount: Long, unit: TimeUnit) = Unit
}
