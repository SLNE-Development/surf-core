package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.util.commandArguments
import dev.slne.surf.core.core.client.friends.util.matchPlayer
import dev.slne.surf.core.core.client.friends.util.resolveUsername
import java.util.*

/**
 * The key of the message shown when the named player is not a friend of the executor.
 */
const val NOT_FRIENDS_KEY = "friends.argument.not-friends"

/**
 * The key of the message shown when the named player has not sent a friend request to the
 * executor.
 */
const val NO_RECEIVED_FRIEND_REQUEST_KEY = "friends.argument.no-received-request"

/**
 * The key of the message shown when the executor has not sent a friend request to the named
 * player.
 */
const val NO_SENT_FRIEND_REQUEST_KEY = "friends.argument.no-sent-request"

/**
 * The friend of [player] named [input] (a name, regardless of case, or a UUID).
 */
suspend fun findFriend(player: UUID, input: String): SurfPlayer? =
    matchPlayer(SurfPlayer(player).friendships.map { it.friendUuid }, input, ::resolveUsername)?.let(::SurfPlayer)

/**
 * The names of the friends of [player] (the UUID where a name is unknown).
 */
suspend fun friendNames(player: UUID): List<String> =
    commandArguments(SurfPlayer(player).friendships.map { it.friendUuid })

/**
 * The player named [input] (a name, regardless of case, or a UUID) who has sent [player] a friend
 * request.
 */
suspend fun findReceivedFriendRequestSender(player: UUID, input: String): SurfPlayer? =
    matchPlayer(SurfPlayer(player).receivedFriendRequests.map { it.senderUuid }, input, ::resolveUsername)
        ?.let(::SurfPlayer)

/**
 * The names of the players who have sent [player] a friend request (the UUID where a name is
 * unknown).
 */
suspend fun receivedFriendRequestNames(player: UUID): List<String> =
    commandArguments(SurfPlayer(player).receivedFriendRequests.map { it.senderUuid })

/**
 * The player named [input] (a name, regardless of case, or a UUID) whom [player] has sent a friend
 * request to.
 */
suspend fun findSentFriendRequestTarget(player: UUID, input: String): SurfPlayer? =
    matchPlayer(SurfPlayer(player).sentFriendRequests.map { it.targetUuid }, input, ::resolveUsername)
        ?.let(::SurfPlayer)

/**
 * The names of the players whom [player] has sent a friend request to (the UUID where a name is
 * unknown).
 */
suspend fun sentFriendRequestNames(player: UUID): List<String> =
    commandArguments(SurfPlayer(player).sentFriendRequests.map { it.targetUuid })
