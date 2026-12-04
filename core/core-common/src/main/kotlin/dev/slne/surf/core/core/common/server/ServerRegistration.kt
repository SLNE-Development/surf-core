package dev.slne.surf.core.core.common.server

import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import kotlinx.serialization.Serializable

/**
 * A backend server's entry in the registry `surf-core:server:backend-registry`: the public
 * [server] and the time of its last heartbeat ([heartbeatAt], epoch milliseconds of the writer's
 * clock). Kept outside [SurfServer] so a heartbeat does not change the value plugins compare.
 */
@Serializable
data class ServerRegistration(val server: SurfServer, val heartbeatAt: Long)

/** A proxy's entry in the registry `surf-core:server:proxy-registry`, see [ServerRegistration]. */
@Serializable
data class ProxyRegistration(val proxy: SurfProxyServer, val heartbeatAt: Long)

/** This entry with [state]. */
fun CommonSurfServer.withState(state: SurfServerState): CommonSurfServer = when (this) {
    is SurfProxyServer -> copy(state = state)
    is SurfServer -> copy(state = state)
}
