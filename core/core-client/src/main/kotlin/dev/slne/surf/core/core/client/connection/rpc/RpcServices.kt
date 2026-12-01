package dev.slne.surf.core.core.client.connection.rpc

import dev.slne.surf.core.core.common.monitoring.timed
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.connection.rpc.ConnectionRpcService

val connectionRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<ConnectionRpcService>().timed() }
