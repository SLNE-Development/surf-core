package dev.slne.surf.core.minestom.friends.command

import dev.slne.surf.api.minestom.command.CommandAPI
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.core.api.SurfCommunityPlayer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.command.*
import dev.slne.surf.core.core.client.friends.friendRequestAnswerFailureMessage
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.CONFIRMATION_LIFETIME
import dev.slne.surf.core.minestom.command.PlayerLookupArgument
import dev.slne.surf.core.minestom.command.asViewer
import dev.slne.surf.core.minestom.command.helpExecutor
import dev.slne.surf.core.minestom.command.page
import dev.slne.surf.core.minestom.command.pageArgument
import dev.slne.surf.core.minestom.command.playerClickEvent
import dev.slne.surf.core.minestom.command.playerExecutorSuspend
import dev.slne.surf.core.minestom.command.visibleOfflinePlayerArgument
import kotlinx.coroutines.Deferred
import net.kyori.adventure.text.Component

private const val PLAYER = "spieler"
private const val FRIEND = "freund"

private suspend fun CommandArguments.resolve(node: String, notFound: Component): SurfCommunityPlayer =
    get<Deferred<SurfCommunityPlayer?>>(node).await() ?: CommandAPI.failWithMessage(notFound)

/**
 * `/friend` with every subcommand; there are no short forms.
 */
fun registerFriendCommands() {
    commandAPICommand("friend") {
        withPermission(CorePermissions.Friends.COMMAND_FRIEND)
        helpExecutor(friendCommandHelp)

        withSubcommand(friendAddCommand("add"))
        withSubcommand(friendListCommand("list"))

        withSubcommand(subcommand("info") {
            withPermission(CorePermissions.Friends.COMMAND_INFO)
            withArguments(PlayerLookupArgument(FRIEND, ::findFriend, ::friendNames))
            playerExecutorSuspend { player, args ->
                val friend = args.resolve(FRIEND, NOT_FRIENDS_MESSAGE)
                player.sendMessage(friendInfoComponent(player.uuid, friend.uuid))
            }
        })

        withSubcommand(subcommand("remove") {
            withPermission(CorePermissions.Friends.COMMAND_REMOVE)
            withArguments(PlayerLookupArgument(FRIEND, ::findFriend, ::friendNames))
            playerExecutorSuspend { player, args ->
                val friend = args.resolve(FRIEND, NOT_FRIENDS_MESSAGE).uuid
                val click = playerClickEvent(CONFIRMATION_LIFETIME) { clicked ->
                    handleFriendRemoveClick(clicked, clicked.uuid, friend)
                }

                player.sendMessage(friendRemoveConfirmation(friend, click))
            }
        })

        withSubcommand(subcommand("requests") {
            withPermission(CorePermissions.Friends.COMMAND_REQUESTS)
            pageArgument()
            playerExecutorSuspend { player, args ->
                player.sendMessage(friendRequestListComponent(player.uuid, args.page))
            }
        })

        withSubcommand(subcommand("accept") {
            withPermission(CorePermissions.Friends.COMMAND_ACCEPT)
            withArguments(PlayerLookupArgument(PLAYER, ::findReceivedFriendRequestSender, ::receivedFriendRequestNames))
            playerExecutorSuspend { player, args ->
                val sender = args.resolve(PLAYER, NO_RECEIVED_FRIEND_REQUEST_MESSAGE)
                friendRequestAnswerFailureMessage(SurfCommunityPlayer(player.uuid).acceptFriendRequest(sender.uuid))
                    ?.let(player::sendMessage)
            }
        })

        withSubcommand(subcommand("deny") {
            withPermission(CorePermissions.Friends.COMMAND_DENY)
            withArguments(PlayerLookupArgument(PLAYER, ::findReceivedFriendRequestSender, ::receivedFriendRequestNames))
            playerExecutorSuspend { player, args ->
                val sender = args.resolve(PLAYER, NO_RECEIVED_FRIEND_REQUEST_MESSAGE)
                friendRequestAnswerFailureMessage(SurfCommunityPlayer(player.uuid).declineFriendRequest(sender.uuid))
                    ?.let(player::sendMessage)
            }
        })

        withSubcommand(subcommand("revoke") {
            withPermission(CorePermissions.Friends.COMMAND_REVOKE)
            withArguments(PlayerLookupArgument(PLAYER, ::findSentFriendRequestTarget, ::sentFriendRequestNames))
            playerExecutorSuspend { player, args ->
                val target = args.resolve(PLAYER, NO_SENT_FRIEND_REQUEST_MESSAGE)
                SurfCommunityPlayer(player.uuid).revokeFriendRequest(target.uuid)
            }
        })
    }
}

/** `/friend add <spieler>`. */
private fun friendAddCommand(name: String): CommandAPICommand = subcommand(name) {
    withPermission(CorePermissions.Friends.COMMAND_ADD)
    visibleOfflinePlayerArgument(PLAYER)
    playerExecutorSuspend { player, args ->
        val target = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
        sendFriendRequest(player.uuid, target)?.let(player::sendMessage)
    }
}

/** `/friend list [seite]`. */
private fun friendListCommand(name: String): CommandAPICommand = subcommand(name) {
    withPermission(CorePermissions.Friends.COMMAND_LIST)
    pageArgument()
    playerExecutorSuspend { player, args ->
        player.sendMessage(friendListComponent(player.uuid, args.page, player.asViewer()))
    }
}
