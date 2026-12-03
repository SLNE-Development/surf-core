package dev.slne.surf.core.core.client.chat.service

import dev.slne.surf.api.core.messages.adventure.uuidOrNull
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.chat.redis.event.DeleteRemoteMessageRedisEvent
import dev.slne.surf.core.core.client.chat.redis.event.MessageDeletedRedisEvent
import dev.slne.surf.core.core.client.chat.util.nameOrUnknown
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.audience.Audience

/**
 * Deletes chat messages on every server and marks them deleted in the history.
 */
object DeletionService {
    /**
     * Deletes [message] for every player on every server (a signed message may have been shown on
     * other servers too, e.g. as clan chat or direct message), marks it deleted in the history and,
     * if [notifyTeam], tells the team on every server.
     *
     * A message without signature cannot be removed from the chat; it is still marked deleted in
     * the history, so the lookup shows the decision, but the team is not told it was deleted.
     *
     * @return whether [message] was removed from the chat, `false` if it has no signature
     */
    suspend fun deleteMessage(
        message: MessageData,
        deleter: Audience? = null,
        deletionReason: String? = null,
        notifyTeam: Boolean = true
    ): Boolean {
        val signature = message.signature
        val redisApi = SurfCoreClient.redisApi

        coroutineScope {
            if (signature != null) {
                // Handled by every server including this one, see ChatRedisListener.
                launch { redisApi.publishEvent(DeleteRemoteMessageRedisEvent(signature)).await() }
            }

            launch {
                HistoryService.markDeleted(
                    message.messageUuid,
                    deleter?.uuidOrNull(),
                    deletionReason
                )
            }

            if (notifyTeam && signature != null) {
                launch {
                    val senderName = message.senderUser().lastKnownNameOrUuid()
                    // Rendered by every server for its team members, see ChatRedisListener.
                    redisApi.publishEvent(
                        MessageDeletedRedisEvent(message, senderName, deleter?.nameOrUnknown())
                    ).await()
                }
            }
        }

        return signature != null
    }
}
