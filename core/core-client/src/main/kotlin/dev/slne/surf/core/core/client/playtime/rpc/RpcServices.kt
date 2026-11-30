package dev.slne.surf.core.core.client.playtime.rpc

import dev.slne.surf.core.core.client.SurfPlayerClient
import dev.slne.surf.core.core.common.playtime.rpc.PlaytimeRpcService

val playtimeRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<PlaytimeRpcService>() }
