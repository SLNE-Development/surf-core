package dev.slne.surf.core.paper.clan.command

import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.greedyStringArgument
import dev.jorel.commandapi.kotlindsl.stringArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.command.args.awaiting
import dev.slne.surf.api.core.command.args.awaitingOrNull
import dev.slne.surf.api.paper.command.args.asyncSignedMessageArgument
import dev.slne.surf.core.api.chat.SurfChatApi
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.clan.ClanTagColor
import dev.slne.surf.core.api.clan.clan.ClanTagColorUpdate
import dev.slne.surf.core.api.clan.invite.ClanInvite
import dev.slne.surf.core.api.clan.member.ClanMember
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.api.paper.command.argument.offlinePlayerArgument
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.clan.chat.formatClanChatMessage
import dev.slne.surf.core.core.client.clan.chat.sendClanChatMessage
import dev.slne.surf.core.core.client.clan.command.ClanAdminActor
import dev.slne.surf.core.core.client.clan.command.ClanAdminCommands
import dev.slne.surf.core.core.client.clan.command.ClanCommands
import dev.slne.surf.core.core.client.clan.command.DISCORD_LINK_SUGGESTIONS
import dev.slne.surf.core.core.client.clan.command.REMOVE_DISCORD_LINK
import dev.slne.surf.core.core.client.clan.command.RoleChange
import dev.slne.surf.core.core.client.clan.command.clanCommandHelp
import dev.slne.surf.core.core.client.clan.command.handleDisbandClick
import dev.slne.surf.core.core.client.clan.command.handleLeaveClick
import dev.slne.surf.core.core.client.clan.command.ClanArgumentNames
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.util.prefixedName
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.CONFIRMATION_LIFETIME
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.command.helpExecutor
import dev.slne.surf.core.paper.command.page
import dev.slne.surf.core.paper.command.pageArgument
import dev.slne.surf.core.paper.command.playerClickEvent
import dev.slne.surf.core.paper.command.playerExecutorSuspend
import dev.slne.surf.core.paper.command.reply
import dev.slne.surf.core.paper.command.toggleArgument
import java.time.OffsetDateTime
import java.util.*
import net.kyori.adventure.chat.SignedMessage
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

private const val PLAYER = ClanArgumentNames.PLAYER
private const val MEMBER = ClanArgumentNames.MEMBER
private const val CLAN = ClanArgumentNames.CLAN
private const val COLOR = ClanArgumentNames.COLOR
private const val MESSAGE = ClanArgumentNames.MESSAGE
private const val ROLE = "role"
private const val TEXT = "text"

/**
 * `/clan` with every subcommand, plus the shortcut `/cc`.
 */
fun registerClanCommands() {
    commandAPICommand("clan") {
        withPermission(CorePermissions.Clan.COMMAND_CLAN)
        helpExecutor(clanCommandHelp)

        subcommand("create") {
            withPermission(CorePermissions.Clan.COMMAND_CREATE)
            stringArgument("name")
            stringArgument("tag")
            playerExecutorSuspend { player, args ->
                val name: String by args
                val tag: String by args
                player.reply(ClanCommands.create(player.uniqueId, name, tag, player.language()))
            }
        }

        subcommand("info") {
            withPermission(CorePermissions.Clan.COMMAND_INFO)
            withOptionalArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                val clan = args.awaitingOrNull<Clan>(CLAN)
                sender.reply(ClanCommands.info((sender as? Player)?.uniqueId, clan, sender.language()))
            }
        }

        subcommand("whois") {
            withPermission(CorePermissions.Clan.COMMAND_WHOIS)
            offlinePlayerArgument(PLAYER)
            anyExecutorSuspend { sender, args ->
                val target = args.awaitingOrNull<SurfPlayer?>(PLAYER) ?: failCommand(sender.translate("common.command.player-not-found"))
                sender.reply(ClanCommands.whois(target.uuid, target.lastKnownNameOrUuid(), sender.language()))
            }
        }

        subcommand("list") {
            withPermission(CorePermissions.Clan.COMMAND_LIST)
            pageArgument()
            anyExecutorSuspend { sender, args -> sender.reply(ClanCommands.list(args.page, sender.language())) }
        }

        subcommand("members") {
            withPermission(CorePermissions.Clan.COMMAND_MEMBERS)
            withOptionalArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                val clan = args.awaitingOrNull<Clan>(CLAN)
                sender.reply(ClanCommands.members(sender.asPlayerViewer(), clan, sender.language()))
            }
        }

        subcommand(clanChatCommand("chat"))

        subcommand("invite") {
            withPermission(CorePermissions.Clan.COMMAND_INVITE)
            offlinePlayerArgument(PLAYER)
            playerExecutorSuspend { player, args ->
                val invitee = args.awaitingOrNull<SurfPlayer?>(PLAYER)
                    ?: failCommand(player.translate("common.command.player-not-found"))
                val inviteeName = invitee.lastKnownNameOrUuid()
                player.reply(ClanCommands.invite(player.uniqueId, player.name, invitee.uuid, inviteeName, player.language()))
            }
        }

        subcommand("revoke") {
            withPermission(CorePermissions.Clan.COMMAND_REVOKE)
            withArguments(PendingClanInviteArgument(PLAYER))
            playerExecutorSuspend { player, args ->
                player.reply(ClanCommands.revoke(player.uniqueId, args.awaiting<ClanInvite>(PLAYER), player.language()))
            }
        }

        subcommand("accept") {
            withPermission(CorePermissions.Clan.COMMAND_ACCEPT)
            withArguments(ClanInviteArgument(CLAN, rejectClanMembers = true))
            playerExecutorSuspend { player, args ->
                player.reply(ClanCommands.accept(player.name, args.awaiting<ClanInvite>(CLAN), player.language()))
            }
        }

        subcommand("deny") {
            withPermission(CorePermissions.Clan.COMMAND_DENY)
            withArguments(ClanInviteArgument(CLAN))
            playerExecutorSuspend { player, args ->
                player.reply(ClanCommands.deny(player.name, args.awaiting<ClanInvite>(CLAN), player.language()))
            }
        }

        subcommand("promote") {
            withPermission(CorePermissions.Clan.COMMAND_PROMOTE)
            withArguments(ClanMemberArgument(MEMBER))
            playerExecutorSuspend { player, args ->
                val member = args.awaiting<ClanMember>(MEMBER)
                player.reply(ClanCommands.changeRole(player.uniqueId, player.name, member, RoleChange.PROMOTED, player.language()))
            }
        }

        subcommand("demote") {
            withPermission(CorePermissions.Clan.COMMAND_DEMOTE)
            withArguments(ClanMemberArgument(MEMBER))
            playerExecutorSuspend { player, args ->
                val member = args.awaiting<ClanMember>(MEMBER)
                player.reply(ClanCommands.changeRole(player.uniqueId, player.name, member, RoleChange.DEMOTED, player.language()))
            }
        }

        subcommand("kick") {
            withPermission(CorePermissions.Clan.COMMAND_KICK)
            withArguments(ClanMemberArgument(MEMBER))
            playerExecutorSuspend { player, args ->
                player.reply(ClanCommands.kick(player.uniqueId, player.name, args.awaiting<ClanMember>(MEMBER), player.language()))
            }
        }

        subcommand("discord") {
            withPermission(CorePermissions.Clan.COMMAND_DISCORD)
            greedyStringArgument(ClanArgumentNames.LINK) {
                includeSuggestions(ArgumentSuggestions.strings(DISCORD_LINK_SUGGESTIONS))
            }
            playerExecutorSuspend { player, args ->
                val link: String by args
                player.reply(ClanCommands.discord(player.uniqueId, link, player.language()))
            }
        }

        subcommand("color") {
            withPermission(CorePermissions.Clan.COMMAND_COLOR)

            subcommand("foreground") {
                withPermission(CorePermissions.Clan.TAG_COLOR_FOREGROUND)
                withArguments(ClanTagColorArgument(COLOR))
                playerExecutorSuspend { player, args ->
                    val color: TextColor by args
                    changeColor(player, ClanTagColor.update { foreground(color) })
                }
            }

            subcommand("background") {
                withPermission(CorePermissions.Clan.TAG_COLOR_BACKGROUND)
                withArguments(ClanTagColorArgument(COLOR))
                playerExecutorSuspend { player, args ->
                    val color: TextColor by args
                    changeColor(player, ClanTagColor.update { background(color) })
                }
            }

            subcommand("shadow") {
                withPermission(CorePermissions.Clan.TAG_COLOR_SHADOW)
                withArguments(ClanTagShadowColorArgument(COLOR))
                playerExecutorSuspend { player, args ->
                    val color: ShadowColor by args
                    changeColor(player, ClanTagColor.update { shadow(color) })
                }
            }
        }

        subcommand("leave") {
            withPermission(CorePermissions.Clan.COMMAND_LEAVE)
            playerExecutorSuspend { player, _ ->
                player.reply(ClanCommands.leave(player.uniqueId, player.language()) { clanUuid ->
                    playerClickEvent(CONFIRMATION_LIFETIME) { clicked ->
                        handleLeaveClick(clicked, clicked.uniqueId, clicked.name, clanUuid)
                    }
                })
            }
        }

        subcommand("delete") {
            withPermission(CorePermissions.Clan.COMMAND_DELETE)
            playerExecutorSuspend { player, _ ->
                player.reply(ClanCommands.delete(player.uniqueId, player.language()) { clanUuid ->
                    playerClickEvent(CONFIRMATION_LIFETIME) { clicked ->
                        handleDisbandClick(clicked, clicked.uniqueId, clanUuid)
                    }
                })
            }
        }
    }

    clanChatCommand("cc").withAliases("clanchat").register()
}

private suspend fun changeColor(player: Player, update: ClanTagColorUpdate) =
    player.reply(ClanCommands.changeColor(player.uniqueId, update, player.language()))

/**
 * `/clan chat <message>`, also registered as `/cc <message>` and `/clanchat <message>`.
 */
private fun clanChatCommand(name: String) = CommandAPICommand(name).apply {
    withPermission(CorePermissions.Clan.COMMAND_CHAT)
    asyncSignedMessageArgument(MESSAGE)

    playerExecutorSuspend { player, args ->
        val clan = SurfClanApi.findClanByPlayer(player.uniqueId) ?: failCommand(player.translate("clan.common.not-in-clan"))
        val message = args.awaiting<SignedMessage>(MESSAGE)
        val formatted = formatClanChatMessage(message.message(), prefixedName(player.uniqueId, player.name))

        sendClanChatMessage(player.uniqueId, clan, message, formatted)

        val messageData = MessageData(
            message = Component.text(message.message()),
            messageUuid = UUID.randomUUID(),
            sender = player.uniqueId,
            receiver = null,
            sentAt = OffsetDateTime.now(),
            server = SurfServer.current().name,
            signature = message.signature(),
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
    PaperAdminAction("reload", CorePermissions.Clan.ADMIN_RELOAD, "clan.admin.help.reload") {
        anyExecutorSuspend { sender, _ -> sender.reply(ClanCommands.reload(sender.language())) }
    },
    PaperAdminAction("invalidatecaches", CorePermissions.Clan.ADMIN_INVALIDATE_CACHES, "clan.admin.help.invalidatecaches") {
        anyExecutorSuspend { sender, _ -> sender.reply(ClanCommands.invalidateCaches(sender.language())) }
    },
    PaperAdminAction("delete", CorePermissions.Clan.ADMIN_DELETE, "clan.admin.help.delete", "<clan>") {
        withArguments(ClanByTagArgument(CLAN))
        anyExecutorSuspend { sender, args -> sender.reply(ClanCommands.adminDelete(args.awaiting<Clan>(CLAN), sender.language())) }
    },
    PaperAdminAction(
        "setrole", CorePermissions.Clan.ADMIN_SET_ROLE, "clan.admin.help.setrole", "<clan> <player> <role>"
    ) {
        withArguments(ClanByTagArgument(CLAN), ClanMemberNameArgument(PLAYER, CLAN), ClanRoleArgument(ROLE))
        anyExecutorSuspend { sender, args ->
            val player: String by args
            val role: ClanMemberRole by args
            sender.reply(
                ClanAdminCommands.setRole(sender.clanAdminActor(), args.awaiting(CLAN), player, role, sender.language())
            )
        }
    },
    PaperAdminAction(
        "transferowner", CorePermissions.Clan.ADMIN_TRANSFER_OWNER, "clan.admin.help.transferowner", "<clan> <player>"
    ) {
        withArguments(ClanByTagArgument(CLAN), ClanMemberNameArgument(PLAYER, CLAN))
        anyExecutorSuspend { sender, args ->
            val player: String by args
            sender.reply(
                ClanAdminCommands.transferOwner(sender.clanAdminActor(), args.awaiting(CLAN), player, sender.language())
            )
        }
    },
    PaperAdminAction("kick", CorePermissions.Clan.ADMIN_KICK, "clan.admin.help.kick", "<clan> <player>") {
        withArguments(ClanByTagArgument(CLAN), ClanMemberNameArgument(PLAYER, CLAN))
        anyExecutorSuspend { sender, args ->
            val player: String by args
            sender.reply(ClanAdminCommands.kick(sender.clanAdminActor(), args.awaiting(CLAN), player, sender.language()))
        }
    },
    PaperAdminAction("add", CorePermissions.Clan.ADMIN_ADD, "clan.admin.help.add", "<clan> <player> [role]") {
        withArguments(ClanByTagArgument(CLAN))
        offlinePlayerArgument(PLAYER)
        withOptionalArguments(ClanRoleArgument(ROLE))
        anyExecutorSuspend { sender, args ->
            val target = args.awaitingOrNull<SurfPlayer?>(PLAYER)
                ?: failCommand(sender.translate("common.command.player-not-found"))
            val role = args.getOrDefault(ROLE, ClanMemberRole.MEMBER) as ClanMemberRole
            sender.reply(
                ClanAdminCommands.add(
                    sender.clanAdminActor(), args.awaiting(CLAN), target.uuid, target.lastKnownNameOrUuid(), role,
                    sender.language()
                )
            )
        }
    },
    PaperAdminAction(
        "description", CorePermissions.Clan.ADMIN_DESCRIPTION, "clan.admin.help.description", "<set|clear> <clan> [text]"
    ) {
        subcommand("set") {
            withArguments(ClanByTagArgument(CLAN))
            greedyStringArgument(TEXT)
            anyExecutorSuspend { sender, args ->
                val text: String by args
                sender.reply(
                    ClanAdminCommands.setDescription(sender.clanAdminActor(), args.awaiting(CLAN), text, sender.language())
                )
            }
        }
        subcommand("clear") {
            withArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                sender.reply(
                    ClanAdminCommands.setDescription(sender.clanAdminActor(), args.awaiting(CLAN), null, sender.language())
                )
            }
        }
    },
    PaperAdminAction(
        "discord", CorePermissions.Clan.ADMIN_DISCORD, "clan.admin.help.discord", "<set|clear> <clan> [link]"
    ) {
        subcommand("set") {
            withArguments(ClanByTagArgument(CLAN))
            greedyStringArgument(ClanArgumentNames.LINK) {
                includeSuggestions(ArgumentSuggestions.strings(DISCORD_LINK_SUGGESTIONS - REMOVE_DISCORD_LINK))
            }
            anyExecutorSuspend { sender, args ->
                val link: String by args
                sender.reply(
                    ClanAdminCommands.setDiscord(sender.clanAdminActor(), args.awaiting(CLAN), link, sender.language())
                )
            }
        }
        subcommand("clear") {
            withArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                sender.reply(
                    ClanAdminCommands.setDiscord(sender.clanAdminActor(), args.awaiting(CLAN), null, sender.language())
                )
            }
        }
    },
    PaperAdminAction("invites", CorePermissions.Clan.ADMIN_INVITES, "clan.admin.help.invites", "<clan>") {
        withArguments(ClanByTagArgument(CLAN))
        anyExecutorSuspend { sender, args ->
            sender.reply(ClanAdminCommands.invites(args.awaiting(CLAN), sender.language()))
        }
    },
    PaperAdminAction(
        "revokeinvite", CorePermissions.Clan.ADMIN_REVOKE_INVITE, "clan.admin.help.revokeinvite", "<clan> <player>"
    ) {
        withArguments(ClanByTagArgument(CLAN), ClanInviteeNameArgument(PLAYER, CLAN))
        anyExecutorSuspend { sender, args ->
            val player: String by args
            sender.reply(
                ClanAdminCommands.revokeInvite(sender.clanAdminActor(), args.awaiting(CLAN), player, sender.language())
            )
        }
    },
)

/** The sender as the actor of a clan admin action, without a uuid for the console. */
private fun CommandSender.clanAdminActor() = ClanAdminActor(name, (this as? Player)?.uniqueId)
