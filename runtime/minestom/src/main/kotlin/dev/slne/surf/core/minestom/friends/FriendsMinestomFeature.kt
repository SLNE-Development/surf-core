package dev.slne.surf.core.minestom.friends

import dev.slne.surf.core.core.client.friends.FriendsClient
import dev.slne.surf.core.core.client.friends.connection.FriendConnectionNotifier
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.friends.command.friendAdminActions
import dev.slne.surf.core.minestom.friends.command.registerFriendCommands
import net.minestom.server.entity.Player

object FriendsMinestomFeature : MinestomFeature {
    override val id = "friends"

    override suspend fun onLoad() {
        FriendsClient.load()
    }

    override suspend fun onEnable() {
        FriendsClient.enable()
        registerFriendCommands()
    }

    override fun adminActions() = friendAdminActions()

    /** Friends are notified network-wide from the proxy's join and quit, see FriendConnectionNotifier. */
    override fun onPlayerJoin(player: Player) {
        FriendConnectionNotifier.onJoinedThisServer(player.uuid)
    }

    override fun onPlayerQuit(player: Player) {
        FriendConnectionNotifier.onQuitThisServer(player.uuid)
    }
}
