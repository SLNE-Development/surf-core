package dev.slne.surf.core.core.client.chat.rpc

import dev.slne.surf.core.core.common.monitoring.timed
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.chat.rpc.ChatFunctionalityRpcService
import dev.slne.surf.core.core.common.chat.rpc.ChatHistoryRpcService
import dev.slne.surf.core.core.common.chat.rpc.ChatIgnoreRpcService
import dev.slne.surf.core.core.common.chat.rpc.ChatModerationRpcService

val chatModerationRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<ChatModerationRpcService>().timed() }
val chatHistoryRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<ChatHistoryRpcService>().timed() }
val chatFunctionalityRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<ChatFunctionalityRpcService>().timed() }
val chatIgnoreRpcService by lazy { SurfCoreClient.rabbitApi.createRpcService<ChatIgnoreRpcService>().timed() }
