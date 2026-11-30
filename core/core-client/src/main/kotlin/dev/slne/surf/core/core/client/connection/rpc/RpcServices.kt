package dev.slne.surf.core.core.client.connection.rpc

import dev.slne.surf.core.core.client.SurfPlayerClient
import dev.slne.surf.core.core.common.connection.rpc.ConnectionRpcService

val connectionRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<ConnectionRpcService>() }
