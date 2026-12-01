package dev.slne.surf.core.core.common.monitoring

import java.net.URI

/**
 * The environment variables of monitoring (docs/monitoring.md). URLs, tokens and passwords only
 * come from here, never from the config store.
 *
 * @property lokiPushUrl the Loki push endpoint; log shipping is off when `null`
 * @property metricsPort the port of `GET /metrics`; off when `null`
 * @property metricsToken the bearer token of the metrics endpoint; without it the endpoint does
 *   not start (fail closed)
 * @property metricsAddress what this process announces as its scrape target (`host:port`)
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
) {
    val logShipping: Boolean get() = lokiPushUrl != null
    val metricsEndpoint: Boolean get() = metricsPort != null && metricsToken != null

    companion object {
        const val LOKI_URL_ENV = "SURF_CORE_LOKI_URL"
        const val LOKI_USER_ENV = "SURF_CORE_LOKI_USER"
        const val LOKI_PASSWORD_ENV = "SURF_CORE_LOKI_PASSWORD"
        const val METRICS_PORT_ENV = "SURF_CORE_METRICS_PORT"
        const val METRICS_TOKEN_ENV = "SURF_CORE_METRICS_TOKEN"
        const val METRICS_ADDRESS_ENV = "SURF_CORE_METRICS_ADDRESS"
        const val NETWORK_ENV = "SURF_CORE_NETWORK"

        const val DEFAULT_NETWORK = "surf"
        const val PUSH_PATH = "/loki/api/v1/push"

        fun read(environment: (String) -> String? = System::getenv): MonitoringEnvironment {
            fun value(name: String) = environment(name)?.trim()?.takeUnless { it.isEmpty() }
            return MonitoringEnvironment(
                lokiPushUrl = value(LOKI_URL_ENV)?.let(::pushUrl),
                lokiUser = value(LOKI_USER_ENV),
                lokiPassword = value(LOKI_PASSWORD_ENV),
                metricsPort = value(METRICS_PORT_ENV)?.toIntOrNull()?.takeIf { it in 1..65535 },
                metricsToken = value(METRICS_TOKEN_ENV),
                metricsAddress = value(METRICS_ADDRESS_ENV),
                network = value(NETWORK_ENV) ?: DEFAULT_NETWORK,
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
 * Who this process is: the labels of its log lines and the common tags of its metrics.
 *
 * @property platform `paper`, `velocity`, `minestom` or `microservice`
 */
data class MonitoringIdentity(
    val network: String,
    val platform: String,
    val server: String,
    val category: String,
)
