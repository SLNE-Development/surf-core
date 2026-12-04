package dev.slne.surf.core.velocity.friends

import com.velocitypowered.api.proxy.Player
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.friends.redis.event.FriendConnectionRedisEvent
import dev.slne.surf.core.velocity.SurfCoreVelocityPlugin
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.core.CoreVelocityFeature
import dev.slne.surf.core.velocity.plugin

/**
 * The friends feature of [SurfCoreVelocityPlugin]. The proxy keeps no friends state; the network
 * joins and quits the servers notify friends from are published by [NetworkConnectionPublisher]
 * from the core feature, because the chat (ending spies on quit) depends on them as well and must
 * not lose them when friends is switched off on the proxy.
 */
object FriendsVelocityFeature : VelocityFeature {
    override val id = "friends"
}

/**
 * Reports network joins and quits, which only the proxy can tell apart from server switches, to
 * every server as [FriendConnectionRedisEvent]; server switches publish nothing. Called by
 * [CoreVelocityFeature], which is always enabled.
 */
object NetworkConnectionPublisher {
    fun onNetworkJoin(player: Player, serverName: String) {
        publish(
            FriendConnectionRedisEvent(
                playerUuid = player.uniqueId,
                online = true,
                serverName = serverName,
            )
        )
    }

    fun onNetworkQuit(player: Player) {
        publish(FriendConnectionRedisEvent(playerUuid = player.uniqueId, online = false))
    }

    private fun publish(event: FriendConnectionRedisEvent) {
        SurfCoreClient.redisApi.publishEvent(event).invokeOnCompletion { error ->
            if (error != null) {
                plugin.logger.warn("Failed to publish the network connection of ${event.playerUuid}", error)
            }
        }
    }
}
