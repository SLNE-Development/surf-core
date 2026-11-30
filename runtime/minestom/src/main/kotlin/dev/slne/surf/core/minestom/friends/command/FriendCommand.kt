package dev.slne.surf.core.minestom.friends.command

import dev.slne.surf.api.minestom.command.CommandAPI
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.core.api.minestom.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.api.minestom.util.surfPlayer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.command.*
import dev.slne.surf.core.core.client.friends.friendRequestAnswerFailureMessage
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.CONFIRMATION_LIFETIME
import dev.slne.surf.core.minestom.command.PlayerLookupArgument
import dev.slne.surf.core.minestom.command.helpExecutor
import dev.slne.surf.core.minestom.command.page
import dev.slne.surf.core.minestom.command.pageArgument
import dev.slne.surf.core.minestom.command.playerClickEvent
import dev.slne.surf.core.minestom.command.playerExecutorSuspend
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import kotlinx.coroutines.Deferred
import net.minestom.server.entity.Player

private const val PLAYER = "spieler"
private const val FRIEND = "freund"

/** The player of [node], or the command fails with the text of [notFoundKey] in [sender]'s language. */
private suspend fun CommandArguments.resolve(sender: Player, node: String, notFoundKey: String): SurfPlayer =
    get<Deferred<SurfPlayer?>>(node).await() ?: CommandAPI.failWithMessage(sender.translate(notFoundKey))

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
                val friend = args.resolve(player, FRIEND, NOT_FRIENDS_KEY)
                player.sendMessage(friendInfoComponent(player.uuid, friend.uuid))
            }
        })

        withSubcommand(subcommand("remove") {
            withPermission(CorePermissions.Friends.COMMAND_REMOVE)
            withArguments(PlayerLookupArgument(FRIEND, ::findFriend, ::friendNames))
            playerExecutorSuspend { player, args ->
                val friend = args.resolve(player, FRIEND, NOT_FRIENDS_KEY).uuid
                val click = playerClickEvent(CONFIRMATION_LIFETIME) { clicked ->
                    handleFriendRemoveClick(clicked, clicked.uuid, friend)
                }

                player.sendMessage(friendRemoveConfirmation(player.uuid, friend, click))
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
                val sender = args.resolve(player, PLAYER, NO_RECEIVED_FRIEND_REQUEST_KEY)
                friendRequestAnswerFailureMessage(
                    player.surfPlayer.acceptFriendRequest(sender.uuid), player.language()
                )?.let(player::sendMessage)
            }
        })

        withSubcommand(subcommand("deny") {
            withPermission(CorePermissions.Friends.COMMAND_DENY)
            withArguments(PlayerLookupArgument(PLAYER, ::findReceivedFriendRequestSender, ::receivedFriendRequestNames))
            playerExecutorSuspend { player, args ->
                val sender = args.resolve(player, PLAYER, NO_RECEIVED_FRIEND_REQUEST_KEY)
                friendRequestAnswerFailureMessage(
                    player.surfPlayer.declineFriendRequest(sender.uuid), player.language()
                )?.let(player::sendMessage)
            }
        })

        withSubcommand(subcommand("revoke") {
            withPermission(CorePermissions.Friends.COMMAND_REVOKE)
            withArguments(PlayerLookupArgument(PLAYER, ::findSentFriendRequestTarget, ::sentFriendRequestNames))
            playerExecutorSuspend { player, args ->
                val target = args.resolve(player, PLAYER, NO_SENT_FRIEND_REQUEST_KEY)
                player.surfPlayer.revokeFriendRequest(target.uuid)
            }
        })
    }
}

/** `/friend add <spieler>`. */
private fun friendAddCommand(name: String): CommandAPICommand = subcommand(name) {
    withPermission(CorePermissions.Friends.COMMAND_ADD)
    offlinePlayerArgument(PLAYER)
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
        player.sendMessage(friendListComponent(player.uuid, args.page, player.asPlayerViewer()))
    }
}
