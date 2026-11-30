package dev.slne.surf.core.core.client.deathmessages.rpc

import dev.slne.surf.core.core.client.SurfPlayerClient
import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRpcService

val deathRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<DeathRpcService>() }
