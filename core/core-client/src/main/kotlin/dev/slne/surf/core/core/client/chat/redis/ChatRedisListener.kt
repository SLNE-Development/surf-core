package dev.slne.surf.core.core.client.chat.redis

import dev.slne.surf.core.core.client.chat.message.format.formatTeamchat
import dev.slne.surf.core.core.client.chat.message.format.messageDeletedNotification
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.processor.post.AiModerationPostChatProcessor
import dev.slne.surf.core.core.client.chat.processor.post.PrivateMessageSpyPostChatProcessor
import dev.slne.surf.core.core.client.chat.redis.event.AiModerationNoticeRedisEvent
import dev.slne.surf.core.core.client.chat.redis.event.DeleteRemoteMessageRedisEvent
import dev.slne.surf.core.core.client.chat.redis.event.MessageDeletedRedisEvent
import dev.slne.surf.core.core.client.chat.redis.event.PrivateMessageSpyRedisEvent
import dev.slne.surf.core.core.client.chat.redis.event.TeamChatRedisEvent
import dev.slne.surf.core.core.client.chat.service.SpyService
import dev.slne.surf.core.core.client.friends.redis.event.FriendConnectionRedisEvent
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.redis.event.OnRedisEvent

/**
 * The chat Redis events every platform handles the same way through [ChatPlatform]. The direct and
 * signed message requests need platform types and are handled by the platform modules.
 *
 * Messages for the team are rendered here, on the receiving server, in each receiver's language.
 */
object ChatRedisListener {
    @OnRedisEvent
    fun onTeamChat(event: TeamChatRedisEvent) {
        ChatPlatform.broadcast(CorePermissions.Chat.TEAM_TEAMCHAT) { language ->
            formatTeamchat(event.messageData, event.senderName, event.senderPrefix, language)
        }
    }

    @OnRedisEvent
    fun onMessageDeleted(event: MessageDeletedRedisEvent) {
        ChatPlatform.broadcast(CorePermissions.Chat.TEAM_NOTIFY_DELETION) { language ->
            messageDeletedNotification(event.messageData, event.senderName, event.deleterName, language)
        }
    }

    @OnRedisEvent
    fun onDeleteRemoteMessage(event: DeleteRemoteMessageRedisEvent) {
        ChatPlatform.deleteMessage(event.messageSignature)
    }

    @OnRedisEvent
    fun onAiModerationNotice(event: AiModerationNoticeRedisEvent) {
        ChatPlatform.launchAsync {
            AiModerationPostChatProcessor.showModerationNotice(event.messageData, event.action)
        }
    }

    @OnRedisEvent
    fun onPrivateMessageSpy(event: PrivateMessageSpyRedisEvent) {
        if (event.spies.none(ChatPlatform::isOnline)) return

        ChatPlatform.launchAsync {
            PrivateMessageSpyPostChatProcessor.showToLocalSpies(event.messageData, event.spies)
        }
    }

    /** A spy who leaves the network stops spying; published by the proxy on a network quit. */
    @OnRedisEvent
    fun onNetworkConnection(event: FriendConnectionRedisEvent) {
        if (!event.online) {
            SpyService.clearPrivateMessageSpies(event.playerUuid)
        }
    }
}
