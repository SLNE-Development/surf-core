package dev.slne.surf.core.paper.chat.command

import com.github.shynixn.mccoroutine.folia.scope
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.StringArgument
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.command.args.awaitingOrNull
import dev.slne.surf.core.api.paper.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.chat.command.ChatCommands
import dev.slne.surf.core.core.client.chat.command.ignoreCommandHelp
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.command.helpExecutor
import dev.slne.surf.core.paper.command.page
import dev.slne.surf.core.paper.command.pageArgument
import dev.slne.surf.core.paper.command.playerExecutorSuspend
import dev.slne.surf.core.paper.command.reply
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.future.future
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * `/ignore add|remove|list`.
 */
fun ignoreCommand() = commandAPICommand("ignore") {
    withPermission(CorePermissions.Chat.COMMAND_IGNORE)
    helpExecutor(ignoreCommandHelp)

    subcommand("add") {
        withPermission(CorePermissions.Chat.COMMAND_IGNORE_ADD)
        offlinePlayerArgument("player")

        playerExecutorSuspend { player, args ->
            val target = args.awaitingOrNull<SurfPlayer?>("player")
                ?: failCommand(player.translate("common.command.player-not-found"))
            val targetName = target.lastKnownNameOrUuid()

            player.reply(ChatCommands.ignoreAdd(player.uniqueId, target.uuid, targetName, player.language()))
        }
    }

    subcommand("remove") {
        withPermission(CorePermissions.Chat.COMMAND_IGNORE_REMOVE)
        withArguments(StringArgument("player").replaceSuggestions(ignoredPlayerSuggestions))

        playerExecutorSuspend { player, args ->
            val name = args["player"] as String
            val target = ChatCommands.findIgnored(player.uniqueId, name)
                ?: failCommand(player.translate(ChatCommands.NOT_IGNORED_KEY, "player" to name))

            player.reply(ChatCommands.ignoreRemove(player.uniqueId, target, name, player.language()))
        }
    }

    subcommand("list") {
        withPermission(CorePermissions.Chat.COMMAND_IGNORE_LIST)
        pageArgument()

        playerExecutorSuspend { player, args ->
            player.reply(ChatCommands.ignoreList(player.uniqueId, args.page, player.language()))
        }
    }
}

private val ignoredPlayerSuggestions = ArgumentSuggestions.stringCollectionAsync<CommandSender> { info ->
    plugin.scope.future {
        val player = info.sender as? Player ?: return@future emptyList()
        ChatCommands.ignoredNames(player.uniqueId)
    }
}
