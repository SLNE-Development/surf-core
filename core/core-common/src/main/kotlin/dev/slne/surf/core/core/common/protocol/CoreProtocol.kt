package dev.slne.surf.core.core.common.protocol

/**
 * Version of surf-core's wire protocol between the client plugins and the microservice (RPC
 * methods and their payloads, see `docs/protocol.md`).
 *
 * Bump [VERSION] with every change an older counterpart cannot handle: a removed or renamed RPC
 * method, field or enum value, a new enum value or sealed subclass in a response, a changed
 * meaning. Additive changes with defaults (a new method nobody old calls, a new optional field)
 * need no bump.
 *
 * Every client asks the microservice for its version once after connecting
 * ([CoreInfoRpcService.protocolVersion]) and reports a mismatch loudly, because the network is
 * meant to be updated as a whole and a mismatch otherwise only shows up as single failing calls.
 */
object CoreProtocol {
    const val VERSION = 1

    /**
     * The problem to report when a client speaking [clientVersion] talks to a microservice
     * speaking [microserviceVersion], `null` if they match.
     */
    fun mismatch(clientVersion: Int, microserviceVersion: Int): String? = when {
        clientVersion == microserviceVersion -> null
        clientVersion < microserviceVersion ->
            "This plugin speaks surf-core protocol $clientVersion, the microservice $microserviceVersion: " +
                    "update this server's surf-core plugin"

        else ->
            "This plugin speaks surf-core protocol $clientVersion, the microservice $microserviceVersion: " +
                    "update the surf-core microservice"
    }
}
