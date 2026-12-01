package dev.slne.surf.core.core.client.deathmessages.rpc

import dev.slne.surf.core.core.common.monitoring.timed
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRpcService

val deathRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<DeathRpcService>().timed() }
