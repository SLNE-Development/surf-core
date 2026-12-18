package dev.slne.surf.core.core.common.player.redis

import dev.slne.surf.redis.event.RedisEvent
import java.util.*
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * Wire form of the network presence events (`dev.slne.surf.core.api.player.event`), published by
 * the node that changed the session ([dev.slne.surf.core.core.client.player.PlayerSessionLifecycle])
 * after the change was stored, and turned into surf-api events on every node by
 * [dev.slne.surf.core.core.common.event.NetworkEventRelay].
 *
 * The groups (server categories) are resolved by the publisher, from the group stored in the
 * session when the player reached the server (`PlayerSession.currentGroup`): neither the publisher
 * nor a receiver may still know a server that has just stopped.
 */
sealed interface PlayerPresenceRedisEvent {
    val uuid: UUID
    val name: String
    val sessionId: UUID
}

/** The player arrived on their first server ([server], group [group]) of the session. */
@Serializable
data class PlayerNetworkJoinRedisEvent(
    override val uuid: @Contextual UUID,
    override val name: String,
    override val sessionId: @Contextual UUID,
    val proxy: String?,
    val server: String,
    val group: String?,
    val transferred: Boolean,
) : RedisEvent(), PlayerPresenceRedisEvent

/** The session of a player that had arrived on a server was removed. */
@Serializable
data class PlayerNetworkQuitRedisEvent(
    override val uuid: @Contextual UUID,
    override val name: String,
    override val sessionId: @Contextual UUID,
    val proxy: String?,
    val lastServer: String?,
    val lastGroup: String?,
) : RedisEvent(), PlayerPresenceRedisEvent

/** The player moved from [from] (group [fromGroup]) to [to] (group [toGroup]). */
@Serializable
data class PlayerServerSwitchRedisEvent(
    override val uuid: @Contextual UUID,
    override val name: String,
    override val sessionId: @Contextual UUID,
    val from: String,
    val fromGroup: String?,
    val to: String,
    val toGroup: String?,
) : RedisEvent(), PlayerPresenceRedisEvent
