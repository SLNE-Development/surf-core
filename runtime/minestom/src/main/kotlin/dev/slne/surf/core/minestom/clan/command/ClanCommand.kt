package dev.slne.surf.core.minestom.clan.command

import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.argument.GreedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.signedMessageArgument
import dev.slne.surf.api.minestom.command.dsl.stringArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.api.chat.SurfChatApi
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.ClanTagColor
import dev.slne.surf.core.api.clan.clan.ClanTagColorUpdate
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.clan.Messages
import dev.slne.surf.core.core.client.clan.chat.formatClanChatMessage
import dev.slne.surf.core.core.client.clan.chat.sendClanChatMessage
import dev.slne.surf.core.core.client.clan.command.ClanCommands
import dev.slne.surf.core.core.client.clan.command.DISCORD_LINK_SUGGESTIONS
import dev.slne.surf.core.core.client.clan.command.RoleChange
import dev.slne.surf.core.core.client.clan.command.clanCommandHelp
import dev.slne.surf.core.core.client.clan.command.handleDisbandClick
import dev.slne.surf.core.core.client.clan.command.handleLeaveClick
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.util.prefixedName
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.api.minestom.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.minestom.command.CONFIRMATION_LIFETIME
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.command.helpExecutor
import dev.slne.surf.core.minestom.command.page
import dev.slne.surf.core.minestom.command.pageArgument
import dev.slne.surf.core.minestom.command.playerClickEvent
import dev.slne.surf.core.minestom.command.playerExecutorSuspend
import dev.slne.surf.core.minestom.command.reply
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.Deferred
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import net.minestom.server.entity.Player

private const val PLAYER = "spieler"
private const val MEMBER = "mitglied"
private const val CLAN = "clan"
private const val COLOR = "farbe"

/**
 * `/clan` with every subcommand, plus the shortcut `/cc`.
 */
fun registerClanCommands() {
    commandAPICommand("clan") {
        withPermission(CorePermissions.Clan.COMMAND_CLAN)
        helpExecutor(clanCommandHelp)

        withSubcommand(subcommand("create") {
            withPermission(CorePermissions.Clan.COMMAND_CREATE)
            stringArgument("name")
            stringArgument("tag")
            playerExecutorSuspend { player, args ->
                val name: String by args
                val tag: String by args
                player.reply(ClanCommands.create(player.uuid, name, tag))
            }
        })

        withSubcommand(subcommand("info") {
            withPermission(CorePermissions.Clan.COMMAND_INFO)
            withOptionalArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                sender.reply(ClanCommands.info((sender as? Player)?.uuid, args.optionalClan(CLAN)))
            }
        })

        withSubcommand(subcommand("whois") {
            withPermission(CorePermissions.Clan.COMMAND_WHOIS)
            offlinePlayerArgument(PLAYER)
            anyExecutorSuspend { sender, args ->
                val target = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                    ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)
                sender.reply(ClanCommands.whois(target.uuid, target.lastKnownNameOrUuid()))
            }
        })

        withSubcommand(subcommand("list") {
            withPermission(CorePermissions.Clan.COMMAND_LIST)
            pageArgument()
            anyExecutorSuspend { sender, args -> sender.reply(ClanCommands.list(args.page)) }
        })

        withSubcommand(subcommand("members") {
            withPermission(CorePermissions.Clan.COMMAND_MEMBERS)
            withOptionalArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                sender.reply(ClanCommands.members(sender.asPlayerViewer(), args.optionalClan(CLAN)))
            }
        })

        withSubcommand(clanChatCommand("chat"))

        withSubcommand(subcommand("invite") {
            withPermission(CorePermissions.Clan.COMMAND_INVITE)
            offlinePlayerArgument(PLAYER)
            playerExecutorSuspend { player, args ->
                val invitee = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                    ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)
                val inviteeName = invitee.lastKnownNameOrUuid()
                player.reply(ClanCommands.invite(player.uuid, player.username, invitee.uuid, inviteeName))
            }
        })

        withSubcommand(subcommand("revoke") {
            withPermission(CorePermissions.Clan.COMMAND_REVOKE)
            withArguments(pendingClanInviteArgument(PLAYER))
            playerExecutorSuspend { player, args ->
                player.reply(ClanCommands.revoke(player.uuid, args.pendingInvite(PLAYER, player.uuid)))
            }
        })

        withSubcommand(subcommand("accept") {
            withPermission(CorePermissions.Clan.COMMAND_ACCEPT)
            withArguments(clanInviteArgument(CLAN))
            playerExecutorSuspend { player, args ->
                if (SurfClanApi.findClanByPlayer(player.uuid) != null) failCommand(Messages.ALREADY_IN_CLAN)
                player.reply(ClanCommands.accept(player.username, args.clanInvite(CLAN)))
            }
        })

        withSubcommand(subcommand("deny") {
            withPermission(CorePermissions.Clan.COMMAND_DENY)
            withArguments(clanInviteArgument(CLAN))
            playerExecutorSuspend { player, args ->
                player.reply(ClanCommands.deny(player.username, args.clanInvite(CLAN)))
            }
        })

        withSubcommand(subcommand("promote") {
            withPermission(CorePermissions.Clan.COMMAND_PROMOTE)
            withArguments(clanMemberArgument(MEMBER))
            playerExecutorSuspend { player, args ->
                val member = args.clanMember(MEMBER, player.uuid)
                player.reply(ClanCommands.changeRole(player.uuid, player.username, member, RoleChange.PROMOTED))
            }
        })

        withSubcommand(subcommand("demote") {
            withPermission(CorePermissions.Clan.COMMAND_DEMOTE)
            withArguments(clanMemberArgument(MEMBER))
            playerExecutorSuspend { player, args ->
                val member = args.clanMember(MEMBER, player.uuid)
                player.reply(ClanCommands.changeRole(player.uuid, player.username, member, RoleChange.DEMOTED))
            }
        })

        withSubcommand(subcommand("kick") {
            withPermission(CorePermissions.Clan.COMMAND_KICK)
            withArguments(clanMemberArgument(MEMBER))
            playerExecutorSuspend { player, args ->
                player.reply(ClanCommands.kick(player.uuid, player.username, args.clanMember(MEMBER, player.uuid)))
            }
        })

        withSubcommand(subcommand("discord") {
            withPermission(CorePermissions.Clan.COMMAND_DISCORD)
            withArguments(GreedyStringArgument("link").replaceSuggestions(ArgumentSuggestions.strings(DISCORD_LINK_SUGGESTIONS)))
            playerExecutorSuspend { player, args ->
                val link: String by args
                player.reply(ClanCommands.discord(player.uuid, link))
            }
        })

        withSubcommand(subcommand("color") {
            withPermission(CorePermissions.Clan.COMMAND_COLOR)

            withSubcommand(subcommand("foreground") {
                withPermission(CorePermissions.Clan.TAG_COLOR_FOREGROUND)
                withArguments(ClanTagColorArgument(COLOR))
                playerExecutorSuspend { player, args ->
                    val farbe: TextColor by args
                    changeColor(player, ClanTagColor.update { foreground(farbe) })
                }
            })

            withSubcommand(subcommand("background") {
                withPermission(CorePermissions.Clan.TAG_COLOR_BACKGROUND)
                withArguments(ClanTagColorArgument(COLOR))
                playerExecutorSuspend { player, args ->
                    val farbe: TextColor by args
                    changeColor(player, ClanTagColor.update { background(farbe) })
                }
            })

            withSubcommand(subcommand("shadow") {
                withPermission(CorePermissions.Clan.TAG_COLOR_SHADOW)
                withArguments(ClanTagShadowColorArgument(COLOR))
                playerExecutorSuspend { player, args ->
                    val farbe: ShadowColor by args
                    changeColor(player, ClanTagColor.update { shadow(farbe) })
                }
            })
        })

        withSubcommand(subcommand("leave") {
            withPermission(CorePermissions.Clan.COMMAND_LEAVE)
            playerExecutorSuspend { player, _ ->
                player.reply(ClanCommands.leave(player.uuid) { clanUuid ->
                    playerClickEvent(CONFIRMATION_LIFETIME) { clicked ->
                        handleLeaveClick(clicked, clicked.uuid, clicked.username, clanUuid)
                    }
                })
            }
        })

        withSubcommand(subcommand("delete") {
            withPermission(CorePermissions.Clan.COMMAND_DELETE)
            playerExecutorSuspend { player, _ ->
                player.reply(ClanCommands.delete(player.uuid) { clanUuid ->
                    playerClickEvent(CONFIRMATION_LIFETIME) { clicked ->
                        handleDisbandClick(clicked, clicked.uuid, clanUuid)
                    }
                })
            }
        })
    }

    clanChatCommand("cc").withAliases("clanchat").register()
}

private suspend fun changeColor(player: Player, update: ClanTagColorUpdate) =
    player.reply(ClanCommands.changeColor(player.uuid, update))

/**
 * `/clan chat <nachricht>`, also registered as `/cc <nachricht>` and `/clanchat <nachricht>`.
 */
private fun clanChatCommand(name: String): CommandAPICommand = subcommand(name) {
    withPermission(CorePermissions.Clan.COMMAND_CHAT)
    signedMessageArgument("nachricht")

    playerExecutorSuspend { player, args ->
        val clan = SurfClanApi.findClanByPlayer(player.uuid) ?: failCommand(Messages.NOT_IN_CLAN)
        val nachricht: SignedMessage by args
        val formatted = formatClanChatMessage(nachricht.message(), prefixedName(player.uuid, player.username))

        sendClanChatMessage(player.uuid, clan, nachricht, formatted)

        val messageData = MessageData(
            message = Component.text(nachricht.message()),
            messageUuid = UUID.randomUUID(),
            sender = player.uuid,
            receiver = null,
            sentAt = OffsetDateTime.now(),
            server = SurfServer.current().name,
            signature = nachricht.signature(),
            type = MessageType("CLAN_CHAT")
        )

        SurfChatApi.logMessage(messageData)
        SurfChatApi.passAutoMod(messageData)
    }
}

/**
 * The actions of `/surfcore clan`.
 */
fun clanAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Clan.ADMIN_RELOAD, "Lädt die Clan-Konfiguration neu") {
        anyExecutorSuspend { sender, _ -> sender.reply(ClanCommands.reload()) }
    },
    MinestomAdminAction("invalidatecaches", CorePermissions.Clan.ADMIN_INVALIDATE_CACHES, "Leert alle Clan-Caches") {
        anyExecutorSuspend { sender, _ -> sender.reply(ClanCommands.invalidateCaches()) }
    },
    MinestomAdminAction("delete", CorePermissions.Clan.ADMIN_DELETE, "Löscht einen Clan", "<clan>") {
        withArguments(ClanByTagArgument(CLAN))
        anyExecutorSuspend { sender, args -> sender.reply(ClanCommands.adminDelete(args.clan(CLAN))) }
    },
)
