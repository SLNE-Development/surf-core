package dev.slne.surf.core.paper.friends

import dev.slne.surf.core.core.client.friends.FriendsClient
import dev.slne.surf.core.core.client.friends.connection.FriendConnectionNotifier
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.friends.command.friendAdminActions
import dev.slne.surf.core.paper.friends.command.registerFriendCommands
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

object PaperFriendsFeature : PaperFeature {
    override val name = "friends"

    override suspend fun onLoad() {
        FriendsClient.load()
    }

    override suspend fun onEnable() {
        FriendsClient.enable()

        registerFriendCommands()
    }

    /**
     * Friends are notified network-wide from the proxy's join and quit (see
     * [FriendConnectionNotifier]); this server only reports joins for the greeting.
     */
    override fun onPlayerJoin(event: PlayerJoinEvent) {
        FriendConnectionNotifier.onJoinedThisServer(event.player.uniqueId)
    }

    override fun onPlayerQuit(event: PlayerQuitEvent) {
        FriendConnectionNotifier.onQuitThisServer(event.player.uniqueId)
    }

    override fun adminActions() = friendAdminActions()
}
