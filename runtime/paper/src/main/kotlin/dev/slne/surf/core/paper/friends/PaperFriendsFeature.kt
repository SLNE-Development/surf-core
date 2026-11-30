package dev.slne.surf.core.paper.friends

import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.core.client.friends.FriendsClient
import dev.slne.surf.core.paper.PaperPlayerFeature
import dev.slne.surf.core.paper.friends.command.friendAdminActions
import dev.slne.surf.core.paper.friends.command.registerFriendCommands
import dev.slne.surf.core.paper.friends.listener.FriendConnectionListener

object PaperFriendsFeature : PaperPlayerFeature {
    override val name = "friends"

    override suspend fun onLoad() {
        FriendsClient.load()
    }

    override suspend fun onEnable() {
        FriendsClient.enable()

        FriendConnectionListener.register()

        registerFriendCommands()
    }

    override fun adminActions() = friendAdminActions()
}
