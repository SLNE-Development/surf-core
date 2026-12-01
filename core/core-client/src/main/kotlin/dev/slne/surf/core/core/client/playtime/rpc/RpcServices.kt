package dev.slne.surf.core.core.client.playtime.rpc

import dev.slne.surf.core.core.common.monitoring.timed
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.playtime.rpc.PlaytimeRpcService

val playtimeRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<PlaytimeRpcService>().timed() }
