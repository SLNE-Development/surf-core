package dev.slne.surf.core.velocity.friends

import com.velocitypowered.api.proxy.Player
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.friends.redis.event.FriendConnectionRedisEvent
import dev.slne.surf.core.velocity.SurfCoreVelocityPlugin
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.plugin

/**
 * The friends feature of [SurfCoreVelocityPlugin]: reports network joins and quits, which only the
 * proxy can tell apart from server switches, to every server as [FriendConnectionRedisEvent];
 * server switches publish nothing.
 */
object FriendsVelocityFeature : VelocityFeature {
    override val id = "friends"

    override suspend fun onNetworkJoin(player: Player, serverName: String) {
        publish(
            FriendConnectionRedisEvent(
                playerUuid = player.uniqueId,
                online = true,
                serverName = serverName,
            )
        )
    }

    override suspend fun onNetworkQuit(player: Player) {
        publish(FriendConnectionRedisEvent(playerUuid = player.uniqueId, online = false))
    }

    private fun publish(event: FriendConnectionRedisEvent) {
        SurfCoreClient.redisApi.publishEvent(event).invokeOnCompletion { error ->
            if (error != null) {
                plugin.logger.warn("Failed to publish friend connection of ${event.playerUuid}", error)
            }
        }
    }
}
