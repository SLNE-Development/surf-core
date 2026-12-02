package dev.slne.surf.core.microservice.error

import dev.slne.surf.core.core.common.monitoring.CoreFeatureAttribution
import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.monitoring.error.ReportingRpcService
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import java.net.InetAddress
import java.nio.file.Path

/**
 * Error reporting in the microservice (docs/error-reporting.md): the Log4j2 appender, the
 * uncaught handler and [registerReportedRpcService] around every RPC service.
 */
object MicroserviceErrorReporting {
    /** The name events of this microservice carry as `server`. */
    const val SERVER_NAME_ENV = "SURF_CORE_SERVER_NAME"

    fun install(dataDirectory: Path) {
        val name = System.getenv(SERVER_NAME_ENV)?.takeUnless { it.isBlank() }
            ?: runCatching { InetAddress.getLocalHost().hostName }.getOrNull()
            ?: "microservice"
        SurfErrorReporter.install(
            CoreMonitoring.errorSetup(
                platform = "microservice",
                ownPlugin = "surf-core-microservice",
                dataDirectory = dataDirectory,
                server = { name },
                serverCategory = { "microservice" },
            )
        )
        // Logs to Loki and the metrics endpoint (docs/monitoring.md).
        CoreMonitoring.install("microservice", name, "microservice")
    }

    fun shutdown() {
        SurfErrorReporter.shutdown()
        // Last, so the log lines of the shutdown are still shipped.
        CoreMonitoring.shutdown()
    }
}

/**
 * Registers [implementation] like `registerRpcService`, wrapped so that every failure of one of its
 * endpoints is reported (tags `rpc.service`, `rpc.method`, the feature from its package).
 */
inline fun <reified Service : Any> ServerRabbitMQApi.registerReportedRpcService(implementation: Service) {
    val feature = CoreFeatureAttribution.featureOf(implementation.javaClass.name)
    registerRpcService(Service::class, ReportingRpcService.wrap(implementation, feature))
}
