package dev.slne.surf.core.core.client.friends.rpc

import dev.slne.surf.core.core.common.monitoring.timed
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.friends.rpc.FriendsRpcService

val friendsRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<FriendsRpcService>().timed() }
