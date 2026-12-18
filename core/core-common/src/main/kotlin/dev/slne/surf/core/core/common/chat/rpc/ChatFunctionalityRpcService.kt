package dev.slne.surf.core.core.common.chat.rpc

import dev.slne.surf.core.core.common.chat.functionality.Functionalities
import dev.slne.surf.rabbitmq.api.rpc.RpcService

/** The chat functionalities of each server, stored by the microservice. */
@RpcService
interface ChatFunctionalityRpcService {
    /** The functionalities of [serverName]; creates the default ones if the server has none yet. */
    suspend fun findFunctionalities(serverName: String): Functionalities

    /** The functionalities of every known server, by server name. */
    suspend fun findAllFunctionalities(): Map<String, Functionalities>

    /** Stores [functionalities] for [serverName], replacing the previous ones. */
    suspend fun saveFunctionalities(serverName: String, functionalities: Functionalities)
}
