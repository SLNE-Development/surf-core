package dev.slne.surf.core.core.common.monitoring

import dev.slne.surf.monitoring.MonitoringHost
import dev.slne.surf.monitoring.MonitoringRuntime
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.monitoring.metrics.RpcMetrics
import dev.slne.surf.redis.RedisApi
import java.nio.file.Path
import java.util.*
import java.util.logging.Level
import java.util.logging.Logger

/**
 * surf-core's use of the monitoring module (`dev.slne.surf.monitoring`, docs/monitoring.md): it
 * describes the process ([MonitoringHost], [errorSetup]), installs logs and metrics, switches them
 * off with the feature switch `monitoring` and announces the scrape target in Redis.
 */
object CoreMonitoring {
    const val FEATURE = "monitoring"

    /** Prefix of every environment variable: `SURF_CORE_LOKI_URL`, `SURF_CORE_SENTRY_DSN`, … */
    const val ENV_PREFIX = "SURF_CORE_"

    private val log = Logger.getLogger("surf-monitoring")

    /** surf-core's version, the release of every error event and the `surf_core_build` metric. */
    val version: String by lazy {
        runCatching {
            CoreMonitoring::class.java.getResourceAsStream("/surf-core-build.properties")?.use { stream ->
                Properties().apply { load(stream) }.getProperty("version")
            }
        }.getOrNull()?.takeUnless { it.isBlank() || it.startsWith("$") } ?: "unknown"
    }

    /** surf-core as the monitoring module's host. */
    class Host(override val platform: String, override val server: String, override val category: String) : MonitoringHost {
        override val version: String get() = CoreMonitoring.version
        override val envPrefix: String get() = ENV_PREFIX
        override val metricPrefix: String get() = "surf.core"
    }

    /** The error reporter's setup for surf-core on [platform], with surf-core's feature attribution. */
    fun errorSetup(
        platform: String,
        ownPlugin: String,
        dataDirectory: Path,
        server: () -> String? = { null },
        serverCategory: () -> String? = { null },
        ownerOf: (String) -> String? = { null },
        pluginNames: () -> Collection<String> = { emptyList() },
    ) = SurfErrorReporter.Setup(
        platform = platform,
        ownPlugin = ownPlugin,
        dataDirectory = dataDirectory,
        release = "surf-core@$version",
        envPrefix = ENV_PREFIX,
        server = server,
        serverCategory = serverCategory,
        ownerOf = ownerOf,
        featureOf = CoreFeatureAttribution::featureOf,
        pluginNames = pluginNames,
    )

    /** Starts logs and metrics as [server] of [category] on [platform]. */
    fun install(platform: String, server: String, category: String) {
        // Friend and clan actions are counted from the microservice's RPC calls.
        RpcMetrics.onServerSuccess = FeatureMetrics::rpcHandled
        MonitoringRuntime.install(Host(platform, server, category))
    }

    /** Announces this process's scrape target for the service discovery, if it has an endpoint. */
    fun announce(redis: RedisApi) {
        val identity = MonitoringRuntime.identity ?: return
        val port = MonitoringRuntime.metricsPort ?: return
        try {
            MetricsTargets.announce(redis, identity, MetricsTargets.defaultAddress(MonitoringRuntime.environment, port))
        } catch (e: Exception) {
            log.log(Level.WARNING, "Could not announce the metrics target", e)
        }
    }

    /** The feature switch `monitoring` is off on this server. */
    fun switchOff() {
        MetricsTargets.withdraw()
        MonitoringRuntime.switchOff()
    }

    /** Stops everything (last step of the platform's shutdown). */
    fun shutdown() {
        runCatching { MetricsTargets.withdraw() }
        MonitoringRuntime.shutdown()
    }
}
