package dev.slne.surf.core.core.common.monitoring

import dev.slne.surf.core.core.common.error.SurfErrorReporter
import dev.slne.surf.core.core.common.monitoring.loki.LokiOptions
import dev.slne.surf.core.core.common.monitoring.loki.LokiShipper
import dev.slne.surf.redis.RedisApi
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Monitoring of one surf-core process (merge plan §14, docs/monitoring.md): log shipping to Loki
 * and the Prometheus metrics endpoint.
 *
 * Lifecycle, driven by the platform:
 * 1. [install] as early as the server's identity is known: starts the metrics registry, the
 *    `/metrics` endpoint (`SURF_CORE_METRICS_PORT` + `SURF_CORE_METRICS_TOKEN`) and the Loki
 *    appender on the root logger (`SURF_CORE_LOKI_URL`).
 * 2. [configure] with the tunables of the config store, once it runs.
 * 3. [announce] once Redis is connected: the scrape target for the service discovery.
 * 4. [shutdown] on disable, or when the feature switch `monitoring` is off on this server.
 */
object SurfMonitoring {
    const val FEATURE = "monitoring"

    private val log: Logger = Logger.getLogger(LokiShipper.LOGGER_NAME)

    @Volatile
    var identity: MonitoringIdentity? = null
        private set

    @Volatile
    var environment: MonitoringEnvironment = MonitoringEnvironment()
        private set

    private var http: MetricsHttpServer? = null
    private var shipper: LokiShipper? = null

    // Not typed as LokiAppender: that class needs log4j-core, which a platform may not have.
    private var detachAppender: (() -> Unit)? = null
    private var setMinimumLevel: ((String) -> Unit)? = null

    val isInstalled: Boolean get() = identity != null

    /**
     * Starts monitoring for this process. [server] and [category] name it in every log line and
     * metric; the network comes from `SURF_CORE_NETWORK`. Safe to call once; later calls are ignored.
     */
    @Synchronized
    fun install(
        platform: String,
        server: String,
        category: String,
        environment: MonitoringEnvironment = MonitoringEnvironment.read(),
        captureLog: Boolean = true,
    ) {
        if (identity != null) return
        val identity = MonitoringIdentity(environment.network, platform, server, category)
        this.identity = identity
        this.environment = environment

        try {
            val registry = SurfMetrics.start(identity)
            val port = environment.metricsPort
            val token = environment.metricsToken
            when {
                port == null -> log.info("${MonitoringEnvironment.METRICS_PORT_ENV} is not set: no metrics endpoint.")
                token == null -> log.warning(
                    "${MonitoringEnvironment.METRICS_PORT_ENV} is set but ${MonitoringEnvironment.METRICS_TOKEN_ENV} is not: the metrics endpoint stays off."
                )

                else -> {
                    http = MetricsHttpServer.start(port, token) { registry.scrape() }
                    log.info("Metrics endpoint on port $port (/metrics)")
                }
            }
        } catch (e: Exception) {
            log.log(Level.WARNING, "Could not start the metrics endpoint", e)
        }

        val url = environment.lokiPushUrl
        if (url == null) {
            log.info("${MonitoringEnvironment.LOKI_URL_ENV} is not set: logs are not shipped to Loki.")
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
            )
            val appender = try {
                dev.slne.surf.core.core.common.monitoring.loki.LokiAppender.attachIfLog4j(shipper)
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

    /** Applies the tunables of the config store (section `monitoring`). */
    fun configure(options: LokiOptions) {
        val sanitized = options.sanitized()
        shipper?.options = sanitized
        setMinimumLevel?.invoke(sanitized.minimumLevel)
    }

    /** Adds a route to the metrics endpoint (the microservice's `/monitoring/targets`). */
    fun route(path: String, handler: () -> MetricsHttpServer.Response) {
        http?.route(path, handler)
    }

    /** Announces this process's scrape target for the service discovery, if it has an endpoint. */
    fun announce(redis: RedisApi) {
        val identity = identity ?: return
        val server = http ?: return
        try {
            MetricsTargets.announce(redis, identity, MetricsTargets.defaultAddress(environment, server.port))
        } catch (e: Exception) {
            log.log(Level.WARNING, "Could not announce the metrics target", e)
        }
    }

    /** Monitoring is switched off on this server: everything stops, buffered lines are dropped. */
    fun switchOff() {
        log.info("Feature '$FEATURE' is switched off on ${identity?.server}: no log shipping and no metrics endpoint.")
        shipper?.clear()
        shutdown()
    }

    /** Stops log shipping (pushing what is left once), the endpoint and the target heartbeat. */
    @Synchronized
    fun shutdown() {
        runCatching { MetricsTargets.withdraw() }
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
