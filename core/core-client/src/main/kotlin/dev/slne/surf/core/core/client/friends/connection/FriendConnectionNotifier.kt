package dev.slne.surf.core.core.client.friends.connection

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import dev.slne.surf.api.core.messages.adventure.sound
import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.friends.FriendsClient
import dev.slne.surf.core.core.client.friends.platform.FriendsPlatform
import dev.slne.surf.core.core.client.friends.redis.event.FriendConnectionRedisEvent
import dev.slne.surf.core.core.client.friends.util.displayName
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.client.vanish.VanishedPlayers
import dev.slne.surf.redis.event.OnRedisEvent
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import java.util.*
import java.util.concurrent.TimeUnit
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.event.ClickEvent

/**
 * Announces players joining and leaving the network to their friends on every server.
 *
 * The proxy publishes [FriendConnectionRedisEvent] once per network join and quit; server switches
 * publish nothing, so friends are never notified twice. Every server notifies the friends it hosts,
 * respecting their friend notification and sound settings.
 *
 * The first server a player joins also greets them. The proxy event and the local join can arrive
 * in either order, so both are recorded and the greeting is sent once both are there.
 */
object FriendConnectionNotifier {
    /** Played to friends with friend sounds enabled when a friend comes online. */
    val ONLINE_SOUND: Sound = friendSound("entity.experience_orb.pickup", pitch = 1.4f)

    /** Played to friends with friend sounds enabled when a friend goes offline. */
    val OFFLINE_SOUND: Sound = friendSound("block.note_block.bass", pitch = 0.8f)

    /** Played to players with friend sounds enabled when they receive a friend request. */
    val REQUEST_SOUND: Sound = friendSound("block.note_block.pling", pitch = 1.6f)

    private fun friendSound(key: String, pitch: Float): Sound = sound {
        type(Key.key(key))
        source(Sound.Source.MASTER)
        volume(0.6f)
        pitch(pitch)
    }

    private val pendingGreetings: Cache<UUID, GreetingState> = Caffeine.newBuilder()
        .expireAfterWrite(1, TimeUnit.MINUTES)
        .build()

    private data class GreetingState(val joinedHere: Boolean, val cameOnline: Boolean)

    /**
     * Records that [uuid] joined this server; greets them if the proxy already reported this as
     * their network join.
     */
    fun onJoinedThisServer(uuid: UUID) {
        if (recordGreeting(uuid, joinedHere = true)) FriendsPlatform.INSTANCE.launch { greet(uuid) }
    }

    /**
     * Forgets the half-recorded greeting of [uuid] when they leave this server. A server switch to
     * this server records only the local join (the proxy publishes nothing for switches); left
     * behind, it would pair with a later network join and greet before the player is here.
     */
    fun onQuitThisServer(uuid: UUID) {
        pendingGreetings.invalidate(uuid)
    }

    @OnRedisEvent
    fun onFriendConnection(event: FriendConnectionRedisEvent) {
        val uuid = event.playerUuid

        // Vanished players stay hidden: only friends who may see them (PlayerVisibility) get a
        // notice. They are still greeted below. The vanish state is read when the event arrives.
        val localPriority = VanishedPlayers.vanishPriority(uuid)

        FriendsPlatform.INSTANCE.launch {
            val targetPriority = localPriority ?: VanishedPlayers.committedVanishPriority(uuid)
            val visibility = PlayerVisibility { if (it == uuid) targetPriority else null }

            if (event.online) {
                announce(uuid, "friends.notify.online", ONLINE_SOUND, visibility)
            } else {
                announce(uuid, "friends.notify.offline", OFFLINE_SOUND, visibility)
            }
        }

        if (event.online && event.serverName == SurfServer.current().name) {
            if (recordGreeting(uuid, joinedHere = false)) {
                FriendsPlatform.INSTANCE.launch { greet(uuid) }
            }
        }
    }

    /**
     * Records one half of the greeting handshake atomically; `true` once both halves are there,
     * which happens exactly once per network join.
     */
    internal fun recordGreeting(uuid: UUID, joinedHere: Boolean): Boolean {
        var complete = false

        pendingGreetings.asMap().compute(uuid) { _, state ->
            val joined = joinedHere || state?.joinedHere == true
            val cameOnline = !joinedHere || state?.cameOnline == true

            if (joined && cameOnline) {
                complete = true
                null
            } else {
                GreetingState(joined, cameOnline)
            }
        }

        return complete
    }

    /**
     * Greets [uuid] with how many of their friends are online on the network (vanished friends they
     * may not see are not counted) and how many friend requests are still open.
     */
    private suspend fun greet(uuid: UUID) {
        val platform = FriendsPlatform.INSTANCE
        val viewer = platform.viewer(uuid) ?: return

        val openFriendRequests = countReceivedFriendRequests(uuid)
        val friendsOnline = SurfFriendsApi.onlineFriendUuids(uuid)
        // Read from Redis where this server's view lacks a friend, so a friend who vanished
        // elsewhere a moment ago is never counted.
        val priorities = friendsOnline.associateWith { VanishedPlayers.committedVanishPriority(it) }
        val onlineFriends = visibleFriendCount(viewer, friendsOnline) { priorities[it] }

        val language = SurfTranslations.language(uuid)

        if (onlineFriends > 0) {
            platform.sendMessage(
                uuid, SurfTranslations.translate(
                    language, "friends.greeting.online-friends",
                    "count" to onlineFriends,
                    "view" to viewButton(language, "friends.greeting.view-friends-hover", "/friend list"),
                )
            )
        }

        if (openFriendRequests > 0) {
            platform.sendMessage(
                uuid, SurfTranslations.translate(
                    language, "friends.greeting.open-requests",
                    "count" to openFriendRequests,
                    "view" to viewButton(language, "friends.greeting.view-requests-hover", "/friend requests"),
                )
            )
        }
    }

    /** The `[Ansehen]` button of the greeting: hovering shows [hoverKey], clicking runs [command]. */
    private fun viewButton(language: String, hoverKey: String, command: String) =
        SurfTranslations.translate(language, "friends.greeting.view-button")
            .hoverEvent(SurfTranslations.translate(language, hoverKey))
            .clickEvent(ClickEvent.runCommand(command))

    /**
     * Tells the friends of [uuid] on this server the text of [key] in their language, if they
     * enabled friend notifications and may see [uuid] according to [visibility], and plays [sound]
     * to those who also enabled friend sounds.
     */
    private suspend fun announce(uuid: UUID, key: String, sound: Sound, visibility: PlayerVisibility) {
        val friendUuids = friendsOnThisServer(uuid)
        if (friendUuids.isEmpty()) return

        val displayName = SurfPlayer(uuid).displayName()
        val platform = FriendsPlatform.INSTANCE

        for (friendUuid in friendUuids) {
            val viewer = platform.viewer(friendUuid) ?: continue
            if (!visibility.canSee(viewer, uuid)) continue
            if (!SurfFriendsApi.friendNotificationsEnabled(friendUuid)) continue

            platform.sendMessage(friendUuid, SurfTranslations.translate(friendUuid, key, "player" to displayName))

            if (SurfFriendsApi.friendSoundsEnabled(friendUuid)) {
                platform.playSound(friendUuid, sound)
            }
        }
    }

    /**
     * How many of [onlineFriends] [viewer] may see (see [PlayerVisibility.canSee]), with the vanish
     * priority of each friend from [vanishPriority] (`null` when not vanished).
     */
    internal fun visibleFriendCount(
        viewer: PlayerViewer,
        onlineFriends: Collection<UUID>,
        vanishPriority: (UUID) -> Int?,
    ): Int {
        val visibility = PlayerVisibility(vanishPriority)
        return onlineFriends.count { visibility.canSee(viewer, it) }
    }

    /**
     * How many friend requests [uuid] has received.
     */
    private fun countReceivedFriendRequests(uuid: UUID): Int {
        val snapshot = FriendsClient.friendRequests.snapshot()
        var count = 0

        for (index in snapshot.indices) {
            if (snapshot[index].targetUuid == uuid) count++
        }

        return count
    }

    /**
     * The friends of [uuid] that are connected to this server.
     */
    private fun friendsOnThisServer(uuid: UUID): List<UUID> {
        val snapshot = FriendsClient.friendships.snapshot()
        val platform = FriendsPlatform.INSTANCE
        val online = ObjectArrayList<UUID>()

        for (index in snapshot.indices) {
            val friendship = snapshot[index]
            if (friendship.playerUuid != uuid) continue
            if (!platform.isOnline(friendship.friendUuid)) continue

            online.add(friendship.friendUuid)
        }

        return online
    }
}
