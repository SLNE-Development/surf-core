package dev.slne.surf.core.minestom.friends.command

import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.core.api.minestom.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.command.FriendAdminCommands
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.command.reply
import kotlinx.coroutines.Deferred

/**
 * The actions of `/surfcore friends`.
 */
fun friendAdminActions() = listOf(
    MinestomAdminAction(
        "cooldown",
        CorePermissions.Friends.ADMIN_COOLDOWN,
        FriendAdminCommands.COOLDOWN_CLEAR_DESCRIPTION,
        FriendAdminCommands.COOLDOWN_CLEAR_ARGUMENTS
    ) {
        withSubcommand(subcommand("clear") {
            offlinePlayerArgument("player")
            offlinePlayerArgument("target", optional = true)

            anyExecutorSuspend { sender, args ->
                val notFound = sender.translate("common.command.player-not-found")
                val player = args.get<Deferred<SurfPlayer?>>("player").await() ?: failCommand(notFound)
                val target = args.getOptional<Deferred<SurfPlayer?>>("target")?.let { deferred ->
                    deferred.await() ?: failCommand(notFound)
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
        })
    },
)
