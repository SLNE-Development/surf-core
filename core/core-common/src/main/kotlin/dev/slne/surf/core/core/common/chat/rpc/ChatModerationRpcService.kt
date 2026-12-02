package dev.slne.surf.core.core.common.chat.rpc

import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationClassificationResult
import dev.slne.surf.rabbitmq.api.rpc.RpcService

/** The log of messages the AI moderation flagged, stored by the microservice. */
@RpcService
interface ChatModerationRpcService {
    suspend fun createModerationLog(
        messageData: MessageData,
        classification: ModerationClassificationResult,
    )
}
