package dev.slne.surf.core.core.client.chat.redis.event

import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.redis.event.RedisEvent
import kotlinx.serialization.Serializable

/**
 * The team chat message [messageData], written by [senderName] (LuckPerms prefix [senderPrefix],
 * taken on the sender's server where LuckPerms has the sender loaded). Every server shows it to its
 * team members, each in their own language.
 */
@Serializable
data class TeamChatRedisEvent(
    val messageData: MessageData,
    val senderName: String,
    val senderPrefix: String,
) : RedisEvent()
