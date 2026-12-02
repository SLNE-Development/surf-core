package dev.slne.surf.core.paper.chat.command

import com.github.shynixn.mccoroutine.folia.scope
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.GreedyStringArgument
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.optionalArgument
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.command.args.awaitingOrNull
import dev.slne.surf.core.api.paper.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.paper.command.argument.playerArgument
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.chat.command.ChatCommands
import dev.slne.surf.core.core.client.chat.command.slowChatCommandHelp
import dev.slne.surf.core.core.client.chat.command.spyCommandHelp
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.core.common.player.nameOrUuid
import dev.slne.surf.core.paper.chat.util.realName
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.command.helpExecutor
import dev.slne.surf.core.paper.command.page
import dev.slne.surf.core.paper.command.pageArgument
import dev.slne.surf.core.paper.command.playerExecutorSuspend
import dev.slne.surf.core.paper.command.reply
import dev.slne.surf.core.paper.command.toggleArgument
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.future

/**
 * The actions of `/surfcore chat`.
 */
fun chatAdminActions() = listOf(
    PaperAdminAction("reload", CorePermissions.Chat.ADMIN_RELOAD, "chat.admin.help.reload") {
        anyExecutorSuspend { sender, _ -> sender.sendMessage(ChatCommands.reload(sender.language())) }
    },

    PaperAdminAction(
        "lookup",
        CorePermissions.Chat.ADMIN_LOOKUP,
        "chat.admin.help.lookup",
        "[--filter value ...]"
    ) {
        optionalArgument(
            GreedyStringArgument("filter").replaceSuggestions(ArgumentSuggestions.stringCollectionAsync { info ->
                val viewer = info.sender.asPlayerViewer()
                val input = info.currentArg.orEmpty()

                plugin.scope.future(Dispatchers.IO) {
                    ChatCommands.lookupSuggestions(input) { prefix ->
                        PlayerVisibility.network.offlinePlayerNames(viewer, prefix)
                    }
                }
            })
        )

        // The history lookup has its own time limit and message, see ChatCommands.lookup.
        anyExecutorSuspend(timeout = null) { sender, args ->
            val filter: String? by args
            val language = sender.language()

            sender.sendMessage(ChatCommands.lookupSearching(language))
            sender.reply(ChatCommands.lookup(filter?.let(ChatCommands::parseLookupQuery), language))
        }
    },

    PaperAdminAction("filters", CorePermissions.Chat.ADMIN_LOOKUP, "chat.admin.help.filters", "[page]") {
        pageArgument()
        anyExecutor { sender, args -> sender.sendMessage(ChatCommands.lookupFilters(args.page, sender.language())) }
    },

    PaperAdminAction("status", CorePermissions.Chat.ADMIN_STATUS, "chat.admin.help.status") {
        anyExecutor { sender, _ -> sender.sendMessage(ChatCommands.chatStatus(sender.language())) }
    },

    PaperAdminAction("toggle", CorePermissions.Chat.ADMIN_TOGGLE, "chat.admin.help.toggle", "<on|off>") {
        toggleArgument("state")

        anyExecutorSuspend { sender, args ->
            val state: Boolean by args

            sender.reply(ChatCommands.chatToggle(state, sender.realName(), sender.language()))
        }
    },

    PaperAdminAction("servers", CorePermissions.Chat.ADMIN_SERVERS, "chat.admin.help.servers", "[page]") {
        pageArgument()
        anyExecutorSuspend { sender, args -> sender.sendMessage(ChatCommands.chatServers(args.page, sender.language())) }
    },

    // The long form of /teamchat (/tc).
    PaperAdminAction("teamchat", CorePermissions.Chat.TEAM_TEAMCHAT, "chat.admin.help.teamchat", "<message>") {
        greedyStringArgument("message")

        playerExecutorSuspend { player, args ->
            ChatCommands.teamchat(player.uniqueId, player.name, args["message"] as String)
        }
    },

    // Reading the private messages of players anywhere in the network. Subcommands only: arguments
    // next to them would be prepended to every subcommand.
    PaperAdminAction("spy", CorePermissions.Chat.TEAM_SPY, "chat.admin.help.spy", "<add|remove|clear>") {
        helpExecutor(spyCommandHelp)

        subcommand("add") {
            playerArgument("player")
            playerExecutorSuspend { player, args ->
                val target = args["player"] as SurfPlayer

                player.reply(ChatCommands.spyAdd(player.uniqueId, target.uuid, target.nameOrUuid(), player.language()))
            }
        }

        subcommand("remove") {
            // Also offline players: spying on a player who left the network continues when they return.
            offlinePlayerArgument("player")
            playerExecutorSuspend { player, args ->
                val target = args.awaitingOrNull<SurfPlayer?>("player")
                    ?: failCommand(player.translate("common.command.player-not-found"))

                player.reply(
                    ChatCommands.spyRemove(player.uniqueId, target.uuid, target.lastKnownNameOrUuid(), player.language())
                )
            }
        }

        subcommand("clear") {
            playerExecutor { player, _ ->
                player.reply(ChatCommands.spyClear(player.uniqueId, player.language()))
            }
        }
    },

    PaperAdminAction("slowchat", CorePermissions.Chat.TEAM_SLOWCHAT, "chat.admin.help.slowchat", "<info|toggle>") {
        helpExecutor(slowChatCommandHelp)

        subcommand("info") {
            anyExecutor { sender, _ -> sender.sendMessage(ChatCommands.slowChatInfo(sender.language())) }
        }

        subcommand("toggle") {
            toggleArgument("state", optional = true)

            anyExecutor { sender, args ->
                val state: Boolean? by args

                sender.reply(ChatCommands.slowChatToggle(state, sender.realName(), sender.language()))
            }
        }
    },
)
