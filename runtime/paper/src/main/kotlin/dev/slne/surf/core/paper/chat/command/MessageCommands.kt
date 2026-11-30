package dev.slne.surf.core.paper.chat.command

import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.slne.surf.api.core.command.args.awaiting
import dev.slne.surf.api.paper.command.args.asyncSignedMessageArgument
import dev.slne.surf.core.api.paper.command.argument.playerArgument
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.chat.command.ChatCommands
import dev.slne.surf.core.core.client.chat.service.ReplyCache
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.chat.service.DirectMessageSender
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.command.playerExecutorSuspend
import net.kyori.adventure.chat.SignedMessage

/**
 * `/msg <player> <message>` with the aliases `/dm`, `/w`, `/whisper`, `/tell` and `/pm`.
 */
fun directMessageCommand() = commandAPICommand("msg") {
    withPermission(CorePermissions.Chat.COMMAND_MSG)
    withAliases("dm", "w", "whisper", "tell", "pm")
    playerArgument("player")
    asyncSignedMessageArgument("message")

    playerExecutorSuspend { player, args ->
        val target = args["player"] as SurfPlayer
        val message = args.awaiting<SignedMessage>("message")

        if (target.uuid == player.uniqueId) failCommand(player.translate(ChatCommands.CANNOT_MESSAGE_YOURSELF_KEY))

        DirectMessageSender.sendMessage(player, message, target.uuid)
    }
}

/**
 * `/reply <message>` (`/r`): answers the last private message.
 */
fun replyCommand() = commandAPICommand("reply") {
    withPermission(CorePermissions.Chat.COMMAND_REPLY)
    withAliases("r")
    asyncSignedMessageArgument("message")

    playerExecutorSuspend { player, args ->
        val message = args.awaiting<SignedMessage>("message")
        val target = ReplyCache.getLastTarget(player.uniqueId)
            ?: failCommand(player.translate(ChatCommands.NO_REPLY_TARGET_KEY))

        if (target == player.uniqueId) failCommand(player.translate(ChatCommands.CANNOT_MESSAGE_YOURSELF_KEY))
        // A vanished target is treated like an offline one.
        PlayerVisibility.network.findOnlinePlayer(player.asPlayerViewer(), target)
            ?: failCommand(player.translate(ChatCommands.NOT_ONLINE_KEY))

        DirectMessageSender.sendMessage(player, message, target)
    }
}
