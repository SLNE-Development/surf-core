package dev.slne.surf.core.paper.chat.command

import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.slne.surf.core.core.client.chat.command.ChatCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.playerExecutorSuspend

/**
 * `/teamchat <message>` (`/tc`): a message to every team member in the network; the shortcut of
 * `/surfcore chat teamchat`.
 */
fun teamchatCommand() = commandAPICommand("teamchat") {
    withAliases("tc")
    withPermission(CorePermissions.Chat.TEAM_TEAMCHAT)
    greedyStringArgument("message")

    playerExecutorSuspend { player, args ->
        ChatCommands.teamchat(player.uniqueId, player.name, args["message"] as String)
    }
}
