package dev.slne.surf.core.core.client.chat.redis.event

import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

/**
 * The chat message [messageData] of [senderName] was deleted, by [deleterName] or (when `null`)
 * automatically. Every server tells its team members, each in their own language.
 */
@Serializable
data class MessageDeletedRedisEvent(
    val messageData: MessageData,
    val senderName: String,
    val deleterName: String?,
) : RedisEvent()
