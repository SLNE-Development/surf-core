package dev.slne.surf.core.paper.chat.command

import com.github.shynixn.mccoroutine.folia.scope
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.GreedyStringArgument
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.optionalArgument
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.core.client.chat.command.ChatCommands
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.chat.util.realName
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.page
import dev.slne.surf.core.paper.command.pageArgument
import dev.slne.surf.core.paper.command.reply
import dev.slne.surf.core.paper.command.toggleArgument
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.future
import org.bukkit.Bukkit

/**
 * The actions of `/surfcore chat`.
 */
fun chatAdminActions() = listOf(
    PaperAdminAction("reload", CorePermissions.Chat.ADMIN_RELOAD, "Lädt die Chat-Konfiguration neu") {
        anyExecutorSuspend { sender, _ -> sender.sendMessage(ChatCommands.reload()) }
    },

    PaperAdminAction(
        "lookup",
        CorePermissions.Chat.ADMIN_LOOKUP,
        "Durchsucht den Chatverlauf (Filter: /surfcore chat filters)",
        "[--filter wert ...]"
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

            sender.sendMessage(ChatCommands.lookupSearching)
            sender.reply(ChatCommands.lookup(filter?.let(ChatCommands::parseLookupQuery)))
        }
    },

    PaperAdminAction("filters", CorePermissions.Chat.ADMIN_LOOKUP, "Erklärt die Filter von lookup", "[seite]") {
        pageArgument()
        anyExecutor { sender, args -> sender.sendMessage(ChatCommands.lookupFilters(args.page)) }
    },

    PaperAdminAction("status", CorePermissions.Chat.ADMIN_STATUS, "Zeigt, ob der Chat auf diesem Server aktiv ist") {
        anyExecutor { sender, _ -> sender.sendMessage(ChatCommands.chatStatus()) }
    },

    PaperAdminAction("toggle", CorePermissions.Chat.ADMIN_TOGGLE, "Schaltet den Chat auf diesem Server an oder aus", "<an|aus>") {
        toggleArgument("zustand")

        anyExecutorSuspend { sender, args ->
            val zustand: Boolean by args

            sender.reply(ChatCommands.chatToggle(zustand, sender.realName()) { notification ->
                Bukkit.broadcast(notification, CorePermissions.Chat.TEAM_NOTIFY_FUNCTIONALITY)
            })
        }
    },

    PaperAdminAction("servers", CorePermissions.Chat.ADMIN_SERVERS, "Zeigt den Chat-Status aller Server", "[seite]") {
        pageArgument()
        anyExecutorSuspend { sender, args -> sender.sendMessage(ChatCommands.chatServers(args.page)) }
    },
)
