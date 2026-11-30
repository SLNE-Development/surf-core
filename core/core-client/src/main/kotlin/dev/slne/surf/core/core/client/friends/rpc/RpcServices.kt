package dev.slne.surf.core.core.client.friends.rpc

import dev.slne.surf.core.core.client.SurfPlayerClient
import dev.slne.surf.core.core.common.friends.rpc.FriendsRpcService

val friendsRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<FriendsRpcService>() }
