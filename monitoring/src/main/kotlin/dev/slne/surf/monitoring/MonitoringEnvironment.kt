package dev.slne.surf.monitoring

import java.net.URI

/**
 * The environment variables of monitoring (docs/monitoring.md), all below a host prefix
 * (surf-core: `SURF_CORE_`, e.g. `SURF_CORE_LOKI_URL`). URLs, tokens and passwords only come from
 * here, never from a config store.
 *
 * @property lokiPushUrl the Loki push endpoint; log shipping is off when `null`
 * @property metricsPort the port of `GET /metrics`; off when `null`
 * @property metricsToken the bearer token of the metrics endpoint; without it the endpoint does
 *   not start (fail closed)
 * @property metricsAddress what this process announces as its scrape target (`host:port`)
 * @property metricsBind the local address the metrics endpoint listens on (e.g. the WARP
 *   address); all interfaces when `null`
 * @property network the `network` label of every log line and metric
 */
data class MonitoringEnvironment(
    val lokiPushUrl: String? = null,
    val lokiUser: String? = null,
    val lokiPassword: String? = null,
    val metricsPort: Int? = null,
    val metricsToken: String? = null,
    val metricsAddress: String? = null,
    val network: String = DEFAULT_NETWORK,
    val prefix: String = DEFAULT_PREFIX,
    val metricsBind: String? = null,
) {
    val logShipping: Boolean get() = lokiPushUrl != null
    val metricsEndpoint: Boolean get() = metricsPort != null && metricsToken != null

    /** The full name of variable [name] (e.g. [LOKI_URL]). */
    fun nameOf(name: String): String = prefix + name

    companion object {
        const val LOKI_URL = "LOKI_URL"
        const val LOKI_USER = "LOKI_USER"
        const val LOKI_PASSWORD = "LOKI_PASSWORD"
        const val METRICS_PORT = "METRICS_PORT"
        const val METRICS_TOKEN = "METRICS_TOKEN"
        const val METRICS_ADDRESS = "METRICS_ADDRESS"
        const val METRICS_BIND = "METRICS_BIND"
        const val NETWORK = "NETWORK"

        const val DEFAULT_PREFIX = "SURF_"
        const val DEFAULT_NETWORK = "surf"
        const val PUSH_PATH = "/loki/api/v1/push"

        fun read(prefix: String = DEFAULT_PREFIX, environment: (String) -> String? = System::getenv): MonitoringEnvironment {
            fun value(name: String) = environment(prefix + name)?.trim()?.takeUnless { it.isEmpty() }
            return MonitoringEnvironment(
                lokiPushUrl = value(LOKI_URL)?.let(::pushUrl),
                lokiUser = value(LOKI_USER),
                lokiPassword = value(LOKI_PASSWORD),
                metricsPort = value(METRICS_PORT)?.toIntOrNull()?.takeIf { it in 1..65535 },
                metricsToken = value(METRICS_TOKEN),
                metricsAddress = value(METRICS_ADDRESS),
                network = value(NETWORK) ?: DEFAULT_NETWORK,
                prefix = prefix,
                metricsBind = value(METRICS_BIND),
            )
        }

        /** `http://loki:3100` and `http://loki:3100/loki/api/v1/push` both mean the push endpoint. */
        fun pushUrl(url: String): String? {
            val uri = runCatching { URI(url.trimEnd('/')) }.getOrNull() ?: return null
            if (uri.scheme !in setOf("http", "https") || uri.host == null) return null
            val path = uri.path.orEmpty()
            return if (path.isEmpty()) "${url.trimEnd('/')}$PUSH_PATH" else url.trimEnd('/')
        }
    }
}

/**
 * Who this process is: the labels of its log lines and the common tags of its metrics. The host
 * provides it (surf-core: the platform plugin from its `config.yml`, the microservice from its
 * environment).
 *
 * @property platform `paper`, `velocity`, `minestom` or `microservice`
 * @property version the host's version (the `build` metric)
 */
data class MonitoringIdentity(
    val network: String,
    val platform: String,
    val server: String,
    val category: String,
    val version: String = "unknown",
)
