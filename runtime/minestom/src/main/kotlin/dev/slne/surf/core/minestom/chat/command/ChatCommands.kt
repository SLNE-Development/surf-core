package dev.slne.surf.core.minestom.chat.command

import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.greedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.signedMessageArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.api.minestom.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.minestom.command.argument.playerArgument
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.chat.command.ChatCommands
import dev.slne.surf.core.core.client.chat.command.ignoreCommandHelp
import dev.slne.surf.core.core.client.chat.command.slowChatCommandHelp
import dev.slne.surf.core.core.client.chat.command.spyCommandHelp
import dev.slne.surf.core.core.client.chat.service.ReplyCache
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.core.common.player.nameOrUuid
import dev.slne.surf.core.minestom.chat.service.DirectMessageService
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.command.helpExecutor
import dev.slne.surf.core.minestom.command.page
import dev.slne.surf.core.minestom.command.pageArgument
import dev.slne.surf.core.minestom.command.playerExecutorSuspend
import dev.slne.surf.core.minestom.command.reply
import dev.slne.surf.core.minestom.command.toggleArgument
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.kyori.adventure.chat.SignedMessage
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Player

private const val PLAYER = "player"
private const val MESSAGE = "message"
private const val STATE = "state"

private val CommandSender.displayedName: String
    get() = (this as? Player)?.username ?: "Console"

/**
 * Registers the player commands of the chat feature and the team chat shortcut; the other team
 * commands are actions of `/surfcore chat`, see [chatAdminActions].
 */
fun registerChatCommands() {
    directMessageCommand()
    replyCommand()
    ignoreCommand()
    teamchatCommand()
}

/** `/msg <player> <message>` with the aliases `/dm`, `/w`, `/whisper`, `/tell` and `/pm`. */
private fun directMessageCommand() = commandAPICommand("msg") {
    withPermission(CorePermissions.Chat.COMMAND_MSG)
    withAliases("dm", "w", "whisper", "tell", "pm")
    playerArgument(PLAYER)
    signedMessageArgument(MESSAGE)

    playerExecutorSuspend { player, args ->
        val target = args.get<SurfPlayer>(PLAYER)
        val message = args.get<SignedMessage>(MESSAGE)

        if (target.uuid == player.uuid) failCommand(player.translate(ChatCommands.CANNOT_MESSAGE_YOURSELF_KEY))

        DirectMessageService.sendMessage(player, message, target.uuid)
    }
}

/** `/reply <message>` (`/r`): answers the last private message. */
private fun replyCommand() = commandAPICommand("reply") {
    withPermission(CorePermissions.Chat.COMMAND_REPLY)
    withAliases("r")
    signedMessageArgument(MESSAGE)

    playerExecutorSuspend { player, args ->
        val message = args.get<SignedMessage>(MESSAGE)
        val target = ReplyCache.getLastTarget(player.uuid)
            ?: failCommand(player.translate(ChatCommands.NO_REPLY_TARGET_KEY))

        if (target == player.uuid) failCommand(player.translate(ChatCommands.CANNOT_MESSAGE_YOURSELF_KEY))
        // A vanished target is treated like an offline one.
        PlayerVisibility.network.findOnlinePlayer(player.asPlayerViewer(), target)
            ?: failCommand(player.translate(ChatCommands.NOT_ONLINE_KEY))

        DirectMessageService.sendMessage(player, message, target)
    }
}

/** `/ignore add|remove|list`. */
private fun ignoreCommand() = commandAPICommand("ignore") {
    withPermission(CorePermissions.Chat.COMMAND_IGNORE)
    helpExecutor(ignoreCommandHelp)

    withSubcommand(subcommand("add") {
        withPermission(CorePermissions.Chat.COMMAND_IGNORE_ADD)
        offlinePlayerArgument(PLAYER)

        playerExecutorSuspend { player, args ->
            val target = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                ?: failCommand(player.translate("common.command.player-not-found"))

            player.reply(
                ChatCommands.ignoreAdd(player.uuid, target.uuid, target.lastKnownNameOrUuid(), player.language())
            )
        }
    })

    withSubcommand(subcommand("remove") {
        withPermission(CorePermissions.Chat.COMMAND_IGNORE_REMOVE)
        withArguments(StringArgument(PLAYER).replaceSuggestions(ArgumentSuggestions.stringCollectionAsync { info ->
            val player = info.sender as? Player ?: return@stringCollectionAsync emptyList()
            ChatCommands.ignoredNames(player.uuid)
        }))

        playerExecutorSuspend { player, args ->
            val name = args.get<String>(PLAYER)
            val target = ChatCommands.findIgnored(player.uuid, name)
                ?: failCommand(player.translate(ChatCommands.NOT_IGNORED_KEY, "player" to name))

            player.reply(ChatCommands.ignoreRemove(player.uuid, target, name, player.language()))
        }
    })

    withSubcommand(subcommand("list") {
        withPermission(CorePermissions.Chat.COMMAND_IGNORE_LIST)
        pageArgument()

        playerExecutorSuspend { player, args ->
            player.reply(ChatCommands.ignoreList(player.uuid, args.page, player.language()))
        }
    })
}

/**
 * `/teamchat <message>` (`/tc`): a message to every team member in the network; the shortcut of
 * `/surfcore chat teamchat`.
 */
private fun teamchatCommand() = commandAPICommand("teamchat") {
    withAliases("tc")
    withPermission(CorePermissions.Chat.TEAM_TEAMCHAT)
    greedyStringArgument(MESSAGE)

    playerExecutorSuspend { player, args ->
        ChatCommands.teamchat(player.uuid, player.username, args.get<String>(MESSAGE))
    }
}

/**
 * The actions of `/surfcore chat`.
 */
fun chatAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Chat.ADMIN_RELOAD, "chat.admin.help.reload") {
        anyExecutorSuspend { sender, _ -> sender.sendMessage(ChatCommands.reload(sender.language())) }
    },

    MinestomAdminAction(
        "lookup",
        CorePermissions.Chat.ADMIN_LOOKUP,
        "chat.admin.help.lookup",
        "[--filter value ...]"
    ) {
        greedyStringArgument("filter", optional = true) {
            replaceSuggestions(ArgumentSuggestions.stringsAsync { info ->
                val viewer = info.sender.asPlayerViewer()

                withContext(Dispatchers.IO) {
                    ChatCommands.lookupSuggestions(info.currentArg) { prefix ->
                        PlayerVisibility.network.offlinePlayerNames(viewer, prefix)
                    }
                }
            })
        }

        // The history lookup has its own time limit and message, see ChatCommands.lookup.
        anyExecutorSuspend(timeout = null) { sender, args ->
            val filter = args.getOptional<String>("filter")
            val language = sender.language()

            sender.sendMessage(ChatCommands.lookupSearching(language))
            sender.reply(ChatCommands.lookup(filter?.let(ChatCommands::parseLookupQuery), language))
        }
    },

    MinestomAdminAction("filters", CorePermissions.Chat.ADMIN_LOOKUP, "chat.admin.help.filters", "[page]") {
        pageArgument()
        anyExecutor { sender, args -> sender.sendMessage(ChatCommands.lookupFilters(args.page, sender.language())) }
    },

    MinestomAdminAction("status", CorePermissions.Chat.ADMIN_STATUS, "chat.admin.help.status") {
        anyExecutor { sender, _ -> sender.sendMessage(ChatCommands.chatStatus(sender.language())) }
    },

    MinestomAdminAction("toggle", CorePermissions.Chat.ADMIN_TOGGLE, "chat.admin.help.toggle", "<on|off>") {
        toggleArgument(STATE)

        anyExecutorSuspend { sender, args ->
            val state = args.get<Boolean>(STATE)

            sender.reply(ChatCommands.chatToggle(state, sender.displayedName, sender.language()))
        }
    },

    MinestomAdminAction("servers", CorePermissions.Chat.ADMIN_SERVERS, "chat.admin.help.servers", "[page]") {
        pageArgument()
        anyExecutorSuspend { sender, args -> sender.sendMessage(ChatCommands.chatServers(args.page, sender.language())) }
    },

    // The long form of /teamchat (/tc).
    MinestomAdminAction("teamchat", CorePermissions.Chat.TEAM_TEAMCHAT, "chat.admin.help.teamchat", "<message>") {
        greedyStringArgument(MESSAGE)

        playerExecutorSuspend { player, args ->
            ChatCommands.teamchat(player.uuid, player.username, args.get<String>(MESSAGE))
        }
    },

    // Reading the private messages of players anywhere in the network. Subcommands only: arguments
    // next to them would be prepended to every subcommand.
    MinestomAdminAction("spy", CorePermissions.Chat.TEAM_SPY, "chat.admin.help.spy", "<add|remove|clear>") {
        helpExecutor(spyCommandHelp)

        withSubcommand(subcommand("add") {
            playerArgument(PLAYER)
            playerExecutorSuspend { player, args ->
                val target = args.get<SurfPlayer>(PLAYER)

                player.reply(ChatCommands.spyAdd(player.uuid, target.uuid, target.nameOrUuid(), player.language()))
            }
        })

        withSubcommand(subcommand("remove") {
            // Also offline players: spying on a player who left the network continues when they return.
            offlinePlayerArgument(PLAYER)
            playerExecutorSuspend { player, args ->
                val target = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                    ?: failCommand(player.translate("common.command.player-not-found"))

                player.reply(
                    ChatCommands.spyRemove(player.uuid, target.uuid, target.lastKnownNameOrUuid(), player.language())
                )
            }
        })

        withSubcommand(subcommand("clear") {
            playerExecutorSuspend { player, _ -> player.reply(ChatCommands.spyClear(player.uuid, player.language())) }
        })
    },

    MinestomAdminAction("slowchat", CorePermissions.Chat.TEAM_SLOWCHAT, "chat.admin.help.slowchat", "<info|toggle>") {
        helpExecutor(slowChatCommandHelp)

        withSubcommand(subcommand("info") {
            anyExecutor { sender, _ -> sender.sendMessage(ChatCommands.slowChatInfo(sender.language())) }
        })

        withSubcommand(subcommand("toggle") {
            toggleArgument(STATE, optional = true)

            anyExecutor { sender, args ->
                val state = args.getOptional<Boolean>(STATE)

                sender.reply(ChatCommands.slowChatToggle(state, sender.displayedName, sender.language()))
            }
        })
    },
)
