package dev.slne.surf.core.core.client.chat.rpc

import dev.slne.surf.core.core.client.SurfPlayerClient
import dev.slne.surf.core.core.common.chat.rpc.ChatFunctionalityRpcService
import dev.slne.surf.core.core.common.chat.rpc.ChatHistoryRpcService
import dev.slne.surf.core.core.common.chat.rpc.ChatIgnoreRpcService
import dev.slne.surf.core.core.common.chat.rpc.ChatModerationRpcService

val chatModerationRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<ChatModerationRpcService>() }
val chatHistoryRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<ChatHistoryRpcService>() }
val chatFunctionalityRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<ChatFunctionalityRpcService>() }
val chatIgnoreRpcService by lazy { SurfPlayerClient.rabbitApi.createRpcService<ChatIgnoreRpcService>() }
