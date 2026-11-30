package dev.slne.surf.core.minestom.chat.command

import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.greedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.playerExecutor
import dev.slne.surf.api.minestom.command.dsl.signedMessageArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.minestom.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.minestom.command.argument.playerArgument
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.SurfCoreClient.redisApi
import dev.slne.surf.core.core.client.chat.command.ChatCommands
import dev.slne.surf.core.core.client.chat.command.ignoreCommandHelp
import dev.slne.surf.core.core.client.chat.command.slowChatCommandHelp
import dev.slne.surf.core.core.client.chat.command.spyCommandHelp
import dev.slne.surf.core.core.client.chat.message.format.formatTeamchat
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.chat.redis.event.TeamBroadcastRedisEvent
import dev.slne.surf.core.core.client.chat.service.HistoryService
import dev.slne.surf.core.core.client.chat.service.ReplyCache
import dev.slne.surf.core.core.client.command.CommandMessages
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
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Player

private const val PLAYER = "spieler"

private val CommandSender.displayedName: String
    get() = (this as? Player)?.username ?: "Konsole"

/**
 * Registers every player and team command of the chat feature.
 */
fun registerChatCommands() {
    directMessageCommand()
    replyCommand()
    ignoreCommand()
    teamchatCommand()
    spyCommand()
    slowChatCommand()
}

/** `/msg <spieler> <nachricht>` with the aliases `/dm`, `/w`, `/whisper`, `/tell` and `/pm`. */
private fun directMessageCommand() = commandAPICommand("msg") {
    withPermission(CorePermissions.Chat.COMMAND_MSG)
    withAliases("dm", "w", "whisper", "tell", "pm")
    playerArgument(PLAYER)
    signedMessageArgument("nachricht")

    playerExecutorSuspend { player, args ->
        val spieler: SurfPlayer by args
        val nachricht: SignedMessage by args

        if (spieler.uuid == player.uuid) failCommand(ChatCommands.CANNOT_MESSAGE_YOURSELF)

        DirectMessageService.sendMessage(player, nachricht, spieler.uuid)
    }
}

/** `/reply <nachricht>` (`/r`): answers the last private message. */
private fun replyCommand() = commandAPICommand("reply") {
    withPermission(CorePermissions.Chat.COMMAND_REPLY)
    withAliases("r")
    signedMessageArgument("nachricht")

    playerExecutorSuspend { player, args ->
        val nachricht: SignedMessage by args
        val target = ReplyCache.getLastTarget(player.uuid) ?: failCommand(ChatCommands.NO_REPLY_TARGET)

        if (target == player.uuid) failCommand(ChatCommands.CANNOT_MESSAGE_YOURSELF)
        // A vanished target is treated like an offline one.
        PlayerVisibility.network.findOnlinePlayer(player.asPlayerViewer(), target)
            ?: failCommand(CommandMessages.PLAYER_NOT_ONLINE)

        DirectMessageService.sendMessage(player, nachricht, target)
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
                ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)

            player.reply(ChatCommands.ignoreAdd(player.uuid, target.uuid, target.lastKnownNameOrUuid()))
        }
    })

    withSubcommand(subcommand("remove") {
        withPermission(CorePermissions.Chat.COMMAND_IGNORE_REMOVE)
        withArguments(StringArgument(PLAYER).replaceSuggestions(ArgumentSuggestions.stringCollectionAsync { info ->
            val player = info.sender as? Player ?: return@stringCollectionAsync emptyList()
            ChatCommands.ignoredNames(player.uuid)
        }))

        playerExecutorSuspend { player, args ->
            val spieler: String by args
            val target = ChatCommands.findIgnored(player.uuid, spieler) ?: failCommand("Du ignorierst $spieler nicht.")

            player.reply(ChatCommands.ignoreRemove(player.uuid, target, spieler))
        }
    })

    withSubcommand(subcommand("list") {
        withPermission(CorePermissions.Chat.COMMAND_IGNORE_LIST)
        pageArgument()

        playerExecutorSuspend { player, args ->
            player.reply(ChatCommands.ignoreList(player.uuid, args.page))
        }
    })
}

/** `/teamchat <nachricht>` (`/tc`): a message to every team member in the network. */
private fun teamchatCommand() = commandAPICommand("teamchat") {
    withAliases("tc")
    withPermission(CorePermissions.Chat.TEAM_TEAMCHAT)
    greedyStringArgument("nachricht")

    playerExecutorSuspend { player, args ->
        val nachricht: String by args
        val messageData = MessageData(
            Component.text(nachricht),
            UUID.randomUUID(),
            player.uuid,
            null,
            OffsetDateTime.now(),
            SurfCoreApi.getCurrentServerName(),
            null,
            MessageType.TEAM
        )

        redisApi.publishEvent(
            TeamBroadcastRedisEvent(formatTeamchat(messageData), CorePermissions.Chat.TEAM_TEAMCHAT)
        ).await()

        HistoryService.logMessage(messageData)
    }
}

/** `/spy add|remove|clear`: reading the private messages of players anywhere in the network. */
private fun spyCommand() = commandAPICommand("spy") {
    withPermission(CorePermissions.Chat.TEAM_SPY)
    helpExecutor(spyCommandHelp)

    withSubcommand(subcommand("add") {
        playerArgument(PLAYER)
        playerExecutorSuspend { player, args ->
            val spieler: SurfPlayer by args

            player.reply(ChatCommands.spyAdd(player.uuid, spieler.uuid, spieler.nameOrUuid()))
        }
    })

    withSubcommand(subcommand("remove") {
        // Also offline players: spying on a player who left the network continues when they return.
        offlinePlayerArgument(PLAYER)
        playerExecutorSuspend { player, args ->
            val spieler = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)

            player.reply(ChatCommands.spyRemove(player.uuid, spieler.uuid, spieler.lastKnownNameOrUuid()))
        }
    })

    withSubcommand(subcommand("clear") {
        playerExecutorSuspend { player, _ -> player.reply(ChatCommands.spyClear(player.uuid)) }
    })
}

/** `/slowchat info|toggle [an|aus]`. */
private fun slowChatCommand() = commandAPICommand("slowchat") {
    withPermission(CorePermissions.Chat.TEAM_SLOWCHAT)
    helpExecutor(slowChatCommandHelp)

    withSubcommand(subcommand("info") {
        anyExecutor { sender, _ -> sender.sendMessage(ChatCommands.slowChatInfo()) }
    })

    withSubcommand(subcommand("toggle") {
        toggleArgument("zustand", optional = true)

        anyExecutor { sender, args ->
            val zustand = args.getOptional<Boolean>("zustand")

            sender.reply(ChatCommands.slowChatToggle(zustand, sender.displayedName) { notification ->
                ChatPlatform.broadcast(notification, CorePermissions.Chat.SLOW_CHAT_NOTIFY)
            })
        }
    })
}

/**
 * The actions of `/surfcore chat`.
 */
fun chatAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Chat.ADMIN_RELOAD, "Lädt die Chat-Konfiguration neu") {
        anyExecutorSuspend { sender, _ -> sender.sendMessage(ChatCommands.reload()) }
    },

    MinestomAdminAction(
        "lookup",
        CorePermissions.Chat.ADMIN_LOOKUP,
        "Durchsucht den Chatverlauf (Filter: /surfcore chat filters)",
        "[--filter wert ...]"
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

            sender.sendMessage(ChatCommands.lookupSearching)
            sender.reply(ChatCommands.lookup(filter?.let(ChatCommands::parseLookupQuery)))
        }
    },

    MinestomAdminAction("filters", CorePermissions.Chat.ADMIN_LOOKUP, "Erklärt die Filter von lookup", "[seite]") {
        pageArgument()
        anyExecutor { sender, args -> sender.sendMessage(ChatCommands.lookupFilters(args.page)) }
    },

    MinestomAdminAction("status", CorePermissions.Chat.ADMIN_STATUS, "Zeigt, ob der Chat auf diesem Server aktiv ist") {
        anyExecutor { sender, _ -> sender.sendMessage(ChatCommands.chatStatus()) }
    },

    MinestomAdminAction("toggle", CorePermissions.Chat.ADMIN_TOGGLE, "Schaltet den Chat auf diesem Server an oder aus", "<an|aus>") {
        toggleArgument("zustand")

        anyExecutorSuspend { sender, args ->
            val zustand: Boolean by args

            sender.reply(ChatCommands.chatToggle(zustand, sender.displayedName) { notification ->
                ChatPlatform.broadcast(notification, CorePermissions.Chat.TEAM_NOTIFY_FUNCTIONALITY)
            })
        }
    },

    MinestomAdminAction("servers", CorePermissions.Chat.ADMIN_SERVERS, "Zeigt den Chat-Status aller Server", "[seite]") {
        pageArgument()
        anyExecutorSuspend { sender, args -> sender.sendMessage(ChatCommands.chatServers(args.page)) }
    },
)
