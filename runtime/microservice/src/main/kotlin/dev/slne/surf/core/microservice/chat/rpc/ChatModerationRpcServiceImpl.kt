package dev.slne.surf.core.microservice.chat.rpc

import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.core.common.chat.aimoderation.ModerationClassificationResult
import dev.slne.surf.core.core.common.chat.rpc.ChatModerationRpcService
import dev.slne.surf.core.microservice.chat.table.ModerationsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction

object ChatModerationRpcServiceImpl : ChatModerationRpcService {
    override suspend fun createModerationLog(
        messageData: MessageData,
        classification: ModerationClassificationResult
    ) = suspendTransaction {
        ModerationsTable.insert {
            it[messageUuid] = messageData.messageUuid
            it[action] = classification.action
            it[flaggedScores] = classification.flaggedScores
        }
        Unit
    }
}
