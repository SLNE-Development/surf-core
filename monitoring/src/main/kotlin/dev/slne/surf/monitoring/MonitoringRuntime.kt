package dev.slne.surf.monitoring

import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.monitoring.loki.LogLine
import dev.slne.surf.monitoring.loki.LoggerAttribution
import dev.slne.surf.monitoring.loki.LokiAppender
import dev.slne.surf.monitoring.loki.LokiOptions
import dev.slne.surf.monitoring.loki.LokiShipper
import dev.slne.surf.monitoring.metrics.MetricsHttpServer
import dev.slne.surf.monitoring.privacy.LogPrivacy
import dev.slne.surf.monitoring.metrics.SurfMetrics
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Monitoring of one process (docs/monitoring.md): log shipping to Loki and the Prometheus metrics
 * endpoint. Independent of surf-core; the host describes itself with a [MonitoringHost].
 *
 * Lifecycle, driven by the host:
 * 1. [install] as early as the host's identity is known, after `SurfErrorReporter.install` (the
 *    plugin and error-code attribution of log lines come from there): starts the metrics registry,
 *    the `/metrics` endpoint (`<prefix>METRICS_PORT` + `<prefix>METRICS_TOKEN`) and the Loki
 *    appender on the root logger (`<prefix>LOKI_URL`).
 * 2. [configure] with the host's tunables, once known.
 * 3. [shutdown] on disable, or [switchOff] when the host switches monitoring off.
 */
object MonitoringRuntime {
    private val log: Logger = Logger.getLogger(LokiShipper.LOGGER_NAME)

    @Volatile
    var identity: MonitoringIdentity? = null
        private set

    @Volatile
    var environment: MonitoringEnvironment = MonitoringEnvironment()
        private set

    private var http: MetricsHttpServer? = null

    @Volatile
    private var shipper: LokiShipper? = null

    // Not typed as LokiAppender: that class needs log4j-core, which a platform may not have.
    private var detachAppender: (() -> Unit)? = null
    private var setMinimumLevel: ((String) -> Unit)? = null

    val isInstalled: Boolean get() = identity != null

    /** The port of the metrics endpoint, `null` when it does not run. */
    val metricsPort: Int? get() = http?.port

    /**
     * Starts monitoring for this process as [host]; the network comes from `<prefix>NETWORK`.
     * Safe to call once; later calls are ignored.
     */
    @Synchronized
    fun install(
        host: MonitoringHost,
        environment: MonitoringEnvironment = MonitoringEnvironment.read(host.envPrefix),
        captureLog: Boolean = true,
    ) {
        if (identity != null) return
        val identity = MonitoringIdentity(environment.network, host.platform, host.server, host.category, host.version)
        this.identity = identity
        this.environment = environment
        SurfMetrics.prefix = host.metricPrefix

        try {
            val registry = SurfMetrics.start(identity)
            val port = environment.metricsPort
            val token = environment.metricsToken
            val portName = environment.nameOf(MonitoringEnvironment.METRICS_PORT)
            when {
                port == null -> log.info("$portName is not set: no metrics endpoint.")
                token == null -> log.warning(
                    "$portName is set but ${environment.nameOf(MonitoringEnvironment.METRICS_TOKEN)} is not: the metrics endpoint stays off."
                )

                else -> {
                    val bind = environment.metricsBind
                    http = MetricsHttpServer.start(port, token, bind) { registry.scrape() }
                    log.info("Metrics endpoint on ${bind ?: "all interfaces"}, port $port (/metrics)")
                }
            }
        } catch (e: Exception) {
            log.log(Level.WARNING, "Could not start the metrics endpoint", e)
        }

        val url = environment.lokiPushUrl
        if (url == null) {
            log.info("${environment.nameOf(MonitoringEnvironment.LOKI_URL)} is not set: logs are not shipped to Loki.")
        } else if (captureLog) {
            startLogShipping(url, environment)
        }
    }

    private fun startLogShipping(url: String, environment: MonitoringEnvironment) {
        try {
            val shipper = LokiShipper(
                identity = { identity ?: error("not installed") },
                transport = LokiShipper.http(url, environment.lokiUser, environment.lokiPassword),
                errorInfo = SurfErrorReporter::logInfoOf,
                pluginOf = LoggerAttribution(SurfErrorReporter::pluginNames, SurfErrorReporter::ownerOf),
            )
            val appender = try {
                LokiAppender.attachIfLog4j(shipper)
            } catch (_: LinkageError) {
                null
            }
            if (appender == null) {
                log.info("No Log4j2 core logger on ${identity?.platform}, logs are not shipped")
                return
            }
            shipper.start()
            this.shipper = shipper
            detachAppender = { appender.detach() }
            setMinimumLevel = { appender.minimumLevel(it) }
            log.info("Shipping logs to Loki ($url)")
        } catch (e: Exception) {
            log.log(Level.WARNING, "Could not start log shipping", e)
        }
    }

    /** Applies the host's tunables of log shipping. */
    fun configure(options: LokiOptions) {
        val sanitized = options.sanitized()
        shipper?.options = sanitized
        LogPrivacy.privateCommands = sanitized.privateCommands
        setMinimumLevel?.invoke(sanitized.minimumLevel)
    }

    /** Adds a route to the metrics endpoint (surf-core's microservice: `/monitoring/targets`). */
    fun route(path: String, handler: () -> MetricsHttpServer.Response) {
        http?.route(path, handler)
    }

    /**
     * Ships an event of [plugin] (the public API's `SurfMonitoring.event`): one INFO line
     * `<name> key=value …` with the fields as structured metadata. Dropped while log shipping is off.
     */
    fun event(plugin: String, name: String, fields: Map<String, String>) {
        val shipper = shipper ?: return
        val now = java.time.Instant.now()
        val text = buildString {
            append(name)
            for ((key, value) in fields) append(' ').append(key).append('=').append(logfmt(value))
        }
        shipper.offer(
            LogLine(
                epochNanos = now.epochSecond * 1_000_000_000L + now.nano,
                level = "INFO",
                logger = plugin,
                thread = Thread.currentThread().name,
                message = text,
                context = linkedMapOf("event" to name) + fields,
                plugin = plugin,
            )
        )
    }

    private fun logfmt(value: String): String =
        if (value.isEmpty() || value.any { it == ' ' || it == '"' || it == '=' }) {
            "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        } else {
            value
        }

    /** Monitoring is switched off on this server: everything stops, buffered lines are dropped. */
    fun switchOff() {
        log.info("Monitoring is switched off on ${identity?.server}: no log shipping and no metrics endpoint.")
        shipper?.clear()
        shutdown()
    }

    /** Stops log shipping (pushing what is left once) and the endpoint. */
    @Synchronized
    fun shutdown() {
        detachAppender?.invoke()
        detachAppender = null
        setMinimumLevel = null
        runCatching { shipper?.stop() }
        shipper = null
        runCatching { http?.stop() }
        http = null
        runCatching { SurfMetrics.stop() }
        identity = null
    }
}
