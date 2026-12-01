package dev.slne.surf.core.core.client.player.rpc

import dev.slne.surf.core.core.common.monitoring.timed
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.player.rpc.HistoryRpcService
import dev.slne.surf.core.core.common.player.rpc.PlayerRpcService

val playerRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<PlayerRpcService>().timed() }
val historyRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<HistoryRpcService>().timed() }
