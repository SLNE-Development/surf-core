package dev.slne.surf.core.core.client.protocol

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.protocol.CoreInfoRpcService
import dev.slne.surf.core.core.common.protocol.CoreProtocol
import dev.slne.surf.monitoring.error.Capture
import dev.slne.surf.monitoring.error.SurfErrorReporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Compares this plugin's [CoreProtocol.VERSION] with the microservice's once after connecting.
 * A mismatch is logged and reported but does not stop the server: the network keeps running on
 * whatever still works until it is updated as a whole.
 */
object ProtocolVersionCheck {
    private val log = logger()

    fun start(scope: CoroutineScope) = scope.launch(Dispatchers.IO) {
        val microserviceVersion = try {
            SurfCoreClient.rabbitApi.createRpcService<CoreInfoRpcService>().protocolVersion()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // An older microservice without CoreInfoRpcService, or none reachable yet.
            log.atWarning().log(
                "Could not check the surf-core protocol version of the microservice (this plugin speaks %d): %s",
                CoreProtocol.VERSION, e.message
            )
            return@launch
        }

        val problem = CoreProtocol.mismatch(CoreProtocol.VERSION, microserviceVersion)
        if (problem == null) {
            log.atInfo().log("surf-core protocol version %d matches the microservice", microserviceVersion)
            return@launch
        }

        log.atSevere().log("%s", problem)
        SurfErrorReporter.reportFailure(problem, Capture.TASK)
    }
}
