package dev.slne.surf.core.velocity.friends

import dev.slne.surf.core.velocity.SurfCoreVelocityPlugin
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.friends.listener.FriendNetworkConnectionListener
import dev.slne.surf.core.velocity.plugin

/**
 * The friends feature of [SurfCoreVelocityPlugin]: reports network joins and quits, which only the
 * proxy can tell apart from server switches, to every server.
 */
object FriendsVelocityFeature : VelocityFeature {
    override val id = "friends"

    override suspend fun onEnable() {
        plugin.eventManager.register(plugin, FriendNetworkConnectionListener)
    }
}
