package dev.slne.surf.core.core.common.transfer

import dev.slne.surf.core.api.server.connection.SurfConnectResult

/**
 * This wire result as the API's [SurfConnectResult]. The wire types keep their 3.0 shape (servers
 * of both versions answer each other's transfer requests); only the API changed.
 */
fun SurfServerConnectResult.toApi(): SurfConnectResult = when (status) {
    SurfServerConnectResult.Status.SUCCESS -> SurfConnectResult.Connected
    SurfServerConnectResult.Status.ALREADY_CONNECTED -> SurfConnectResult.AlreadyConnected
    SurfServerConnectResult.Status.CONNECTION_IN_PROGRESS -> SurfConnectResult.InProgress
    SurfServerConnectResult.Status.SERVER_NOT_FOUND -> SurfConnectResult.ServerNotFound
    SurfServerConnectResult.Status.NO_PROXY -> SurfConnectResult.NoProxy
    SurfServerConnectResult.Status.CONNECTION_CANCELLED -> SurfConnectResult.Denied(deniedBy, velocityMessage)
    SurfServerConnectResult.Status.SERVER_DISCONNECTED -> SurfConnectResult.Kicked(velocityMessage)
    SurfServerConnectResult.Status.UNKNOWN_ERROR -> SurfConnectResult.Failed(velocityMessage)
}

/** This wire result of a proxy transfer as the API's [SurfConnectResult]. */
fun SurfProxyServerConnectionResult.toApi(): SurfConnectResult = when (status) {
    SurfProxyServerConnectionResult.Status.SUCCESS -> SurfConnectResult.Connected
    SurfProxyServerConnectionResult.Status.ALREADY_CONNECTED -> SurfConnectResult.AlreadyConnected
    SurfProxyServerConnectionResult.Status.ALREADY_TRANSFERRING -> SurfConnectResult.InProgress
    SurfProxyServerConnectionResult.Status.SERVER_NOT_FOUND -> SurfConnectResult.ServerNotFound
    SurfProxyServerConnectionResult.Status.NO_PROXY -> SurfConnectResult.NoProxy
    SurfProxyServerConnectionResult.Status.ERR_UNKNOWN -> SurfConnectResult.Failed(null)
}
