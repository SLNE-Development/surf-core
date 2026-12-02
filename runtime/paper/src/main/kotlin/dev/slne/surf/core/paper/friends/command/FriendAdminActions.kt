package dev.slne.surf.core.paper.friends.command

import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.command.args.awaitingOrNull
import dev.slne.surf.core.api.paper.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.command.FriendAdminCommands
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.command.reply

/**
 * The actions of `/surfcore friends`.
 */
fun friendAdminActions() = listOf(
    PaperAdminAction(
        "cooldown",
        CorePermissions.Friends.ADMIN_COOLDOWN,
        FriendAdminCommands.COOLDOWN_CLEAR_DESCRIPTION,
        FriendAdminCommands.COOLDOWN_CLEAR_ARGUMENTS
    ) {
        subcommand("clear") {
            offlinePlayerArgument("player")
            offlinePlayerArgument("target", optional = true)

            anyExecutorSuspend { sender, args ->
                val notFound = sender.translate("common.command.player-not-found")
                val player = args.awaitingOrNull<SurfPlayer?>("player") ?: failCommand(notFound)
                val hasTarget = args.getOptional("target").isPresent
                val target = if (hasTarget) {
                    args.awaitingOrNull<SurfPlayer?>("target") ?: failCommand(notFound)
                } else {
                    null
                }

                sender.reply(
                    FriendAdminCommands.clearCooldowns(
                        player.uuid,
                        player.lastKnownNameOrUuid(),
                        target?.uuid,
                        target?.lastKnownNameOrUuid(),
                        sender.language()
                    )
                )
            }
        }
    },
)
