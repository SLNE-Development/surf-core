package dev.slne.surf.core.core.client.friends.redis.listener

import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.player.sendText
import dev.slne.surf.core.core.client.friends.connection.FriendConnectionNotifier
import dev.slne.surf.core.core.client.friends.platform.FriendsPlatform
import dev.slne.surf.core.core.client.friends.redis.event.FriendsAction
import dev.slne.surf.core.core.client.friends.redis.event.FriendsRedisEvent
import dev.slne.surf.core.core.client.friends.util.commandArgument
import dev.slne.surf.core.core.client.friends.util.displayName
import dev.slne.surf.core.core.client.friends.util.resolveUsername
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.redis.event.OnRedisEvent
import java.util.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent

/**
 * Notifies the players on this server about the friends actions of [FriendsRedisEvent], each in
 * their own language.
 */
object FriendsRedisListener {
    @OnRedisEvent
    fun onFriendsEvent(event: FriendsRedisEvent) = FriendsPlatform.INSTANCE.launch {
        val executor = SurfPlayer(event.executorUuid).takeIf(::isOnThisServer)
        val target = SurfPlayer(event.targetUuid).takeIf(::isOnThisServer)

        if (executor == null && target == null) return@launch

        when (event.action) {
            FriendsAction.REQUEST_SENT -> onRequestSent(event, executor, target)
            FriendsAction.REQUEST_REVOKED -> onRequestRevoked(event, executor, target)
            FriendsAction.REQUEST_ACCEPTED -> onRequestAccepted(event, executor, target)
            FriendsAction.REQUEST_DECLINED -> onRequestDeclined(event, executor, target)
            FriendsAction.FRIENDSHIP_REMOVED -> onFriendshipRemoved(event, executor, target)
        }
    }

    private suspend fun onRequestAccepted(event: FriendsRedisEvent, executor: SurfPlayer?, target: SurfPlayer?) {
        target?.sendKey("friends.request.accepted-target", "player" to displayNameOf(event.executorUuid))

        if (target != null && SurfFriendsApi.friendSoundsEnabled(target.uuid)) {
            FriendsPlatform.INSTANCE.playSound(target.uuid, FriendConnectionNotifier.ONLINE_SOUND)
        }

        executor?.sendKey("friends.request.accepted-executor", "player" to displayNameOf(event.targetUuid))
    }

    private suspend fun onRequestDeclined(event: FriendsRedisEvent, executor: SurfPlayer?, target: SurfPlayer?) {
        target?.sendKey("friends.request.declined-target", "player" to displayNameOf(event.executorUuid))
        executor?.sendKey("friends.request.declined-executor", "player" to displayNameOf(event.targetUuid))
    }

    private suspend fun onRequestRevoked(event: FriendsRedisEvent, executor: SurfPlayer?, target: SurfPlayer?) {
        target?.sendKey("friends.request.revoked-target", "player" to displayNameOf(event.executorUuid))
        executor?.sendKey("friends.request.revoked-executor", "player" to displayNameOf(event.targetUuid))
    }

    /**
     * The target is only notified if they enabled friend request notifications. This is checked
     * here, on the server hosting the target, because only that server has their settings cached.
     */
    private suspend fun onRequestSent(event: FriendsRedisEvent, executor: SurfPlayer?, target: SurfPlayer?) {
        val executorUuid = event.executorUuid
        val targetUuid = event.targetUuid

        if (target != null && SurfFriendsApi.friendRequestNotificationsEnabled(targetUuid)) {
            val executorName = displayNameOf(executorUuid)
            // The buttons run the commands, which find the request by the sender's name or UUID.
            val executorCommandName = commandArgument(resolveUsername(executorUuid), executorUuid)
            val language = SurfTranslations.language(targetUuid)

            if (SurfFriendsApi.friendSoundsEnabled(targetUuid)) {
                FriendsPlatform.INSTANCE.playSound(targetUuid, FriendConnectionNotifier.REQUEST_SOUND)
            }

            target.sendComponent(
                SurfTranslations.translate(
                    language, "friends.request.received",
                    "player" to executorName,
                    "accept" to button(
                        language, "friends.request.accept-symbol", "friends.request.accept-hover", executorName,
                        "/friend accept $executorCommandName"
                    ),
                    "deny" to button(
                        language, "friends.request.deny-symbol", "friends.request.deny-hover", executorName,
                        "/friend deny $executorCommandName"
                    ),
                )
            )
        }

        if (executor != null) {
            val targetName = resolveUsername(targetUuid)
            val language = SurfTranslations.language(executor.uuid)

            executor.sendComponent(
                SurfTranslations.translate(
                    language, "friends.request.sent",
                    "player" to displayName(targetName),
                    "revoke" to SurfTranslations.translate(language, "friends.request.revoke-button")
                        .clickEvent(ClickEvent.runCommand("/friend revoke ${commandArgument(targetName, targetUuid)}")),
                )
            )
        }
    }

    private suspend fun onFriendshipRemoved(event: FriendsRedisEvent, executor: SurfPlayer?, target: SurfPlayer?) {
        target?.sendKey("friends.remove.removed-target", "player" to displayNameOf(event.executorUuid))
        executor?.sendKey("friends.remove.removed-executor", "player" to displayNameOf(event.targetUuid))
    }

    /** The [✔]/[❌] button of a received request: [symbolKey], hovering shows [hoverKey], clicking runs [command]. */
    private fun button(language: String, symbolKey: String, hoverKey: String, player: Component, command: String) =
        SurfTranslations.translate(language, symbolKey)
            .hoverEvent(SurfTranslations.translate(language, hoverKey, "player" to player))
            .clickEvent(ClickEvent.runCommand(command))

    private suspend fun SurfPlayer.sendKey(key: String, vararg placeholders: Pair<String, Any?>) =
        sendComponent(SurfTranslations.translate(uuid, key, *placeholders))

    private suspend fun SurfPlayer.sendComponent(message: Component) = sendText { append(message) }

    private suspend fun displayNameOf(uuid: UUID) = SurfPlayer(uuid).displayName()

    private fun isOnThisServer(surfPlayer: SurfPlayer) = FriendsPlatform.INSTANCE.isOnline(surfPlayer.uuid)
}
