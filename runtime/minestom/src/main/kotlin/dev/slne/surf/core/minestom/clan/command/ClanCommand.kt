package dev.slne.surf.core.minestom.clan.command

import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.argument.GreedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.commandAPICommand
import dev.slne.surf.api.minestom.command.dsl.greedyStringArgument
import dev.slne.surf.api.minestom.command.dsl.signedMessageArgument
import dev.slne.surf.api.minestom.command.dsl.stringArgument
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.api.chat.SurfChatApi
import dev.slne.surf.core.api.chat.message.MessageData
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.clan.clan.ClanTagColor
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.api.clan.clan.ClanTagColorUpdate
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.clan.chat.formatClanChatMessage
import dev.slne.surf.core.core.client.clan.chat.sendClanChatMessage
import dev.slne.surf.core.core.client.clan.command.ClanArgumentNames
import dev.slne.surf.core.core.client.clan.command.ClanAdminActor
import dev.slne.surf.core.core.client.clan.command.ClanAdminCommands
import dev.slne.surf.core.core.client.clan.command.ClanCommands
import dev.slne.surf.core.core.client.clan.command.DISCORD_LINK_SUGGESTIONS
import dev.slne.surf.core.core.client.clan.command.REMOVE_DISCORD_LINK
import dev.slne.surf.core.core.client.clan.command.RoleChange
import dev.slne.surf.core.core.client.clan.command.clanCommandHelp
import dev.slne.surf.core.core.client.clan.command.handleDisbandClick
import dev.slne.surf.core.core.client.clan.command.handleLeaveClick
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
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
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Player

private const val PLAYER = ClanArgumentNames.PLAYER
private const val MEMBER = ClanArgumentNames.MEMBER
private const val CLAN = ClanArgumentNames.CLAN
private const val COLOR = ClanArgumentNames.COLOR
private const val ROLE = "role"
private const val TEXT = "text"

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
                player.reply(ClanCommands.create(player.uuid, name, tag, player.language()))
            }
        })

        withSubcommand(subcommand("info") {
            withPermission(CorePermissions.Clan.COMMAND_INFO)
            withOptionalArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                sender.reply(ClanCommands.info((sender as? Player)?.uuid, args.optionalClan(CLAN, sender), sender.language()))
            }
        })

        withSubcommand(subcommand("whois") {
            withPermission(CorePermissions.Clan.COMMAND_WHOIS)
            offlinePlayerArgument(PLAYER)
            anyExecutorSuspend { sender, args ->
                val target = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                    ?: failCommand(sender.translate("common.command.player-not-found"))
                sender.reply(ClanCommands.whois(target.uuid, target.lastKnownNameOrUuid(), sender.language()))
            }
        })

        withSubcommand(subcommand("list") {
            withPermission(CorePermissions.Clan.COMMAND_LIST)
            pageArgument()
            anyExecutorSuspend { sender, args -> sender.reply(ClanCommands.list(args.page, sender.language())) }
        })

        withSubcommand(subcommand("members") {
            withPermission(CorePermissions.Clan.COMMAND_MEMBERS)
            withOptionalArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                sender.reply(
                    ClanCommands.members(sender.asPlayerViewer(), args.optionalClan(CLAN, sender), sender.language())
                )
            }
        })

        withSubcommand(clanChatCommand("chat"))

        withSubcommand(subcommand("invite") {
            withPermission(CorePermissions.Clan.COMMAND_INVITE)
            offlinePlayerArgument(PLAYER)
            playerExecutorSuspend { player, args ->
                val invitee = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                    ?: failCommand(player.translate("common.command.player-not-found"))
                val inviteeName = invitee.lastKnownNameOrUuid()
                player.reply(
                    ClanCommands.invite(player.uuid, player.username, invitee.uuid, inviteeName, player.language())
                )
            }
        })

        withSubcommand(subcommand("revoke") {
            withPermission(CorePermissions.Clan.COMMAND_REVOKE)
            withArguments(pendingClanInviteArgument(PLAYER))
            playerExecutorSuspend { player, args ->
                player.reply(ClanCommands.revoke(player.uuid, args.pendingInvite(PLAYER, player), player.language()))
            }
        })

        withSubcommand(subcommand("accept") {
            withPermission(CorePermissions.Clan.COMMAND_ACCEPT)
            withArguments(clanInviteArgument(CLAN))
            playerExecutorSuspend { player, args ->
                if (SurfClanApi.findClanByPlayer(player.uuid) != null) {
                    failCommand(player.translate("clan.common.already-in-clan"))
                }
                player.reply(ClanCommands.accept(player.username, args.clanInvite(CLAN, player), player.language()))
            }
        })

        withSubcommand(subcommand("deny") {
            withPermission(CorePermissions.Clan.COMMAND_DENY)
            withArguments(clanInviteArgument(CLAN))
            playerExecutorSuspend { player, args ->
                player.reply(ClanCommands.deny(player.username, args.clanInvite(CLAN, player), player.language()))
            }
        })

        withSubcommand(subcommand("promote") {
            withPermission(CorePermissions.Clan.COMMAND_PROMOTE)
            withArguments(clanMemberArgument(MEMBER))
            playerExecutorSuspend { player, args ->
                val member = args.clanMember(MEMBER, player)
                player.reply(
                    ClanCommands.changeRole(player.uuid, player.username, member, RoleChange.PROMOTED, player.language())
                )
            }
        })

        withSubcommand(subcommand("demote") {
            withPermission(CorePermissions.Clan.COMMAND_DEMOTE)
            withArguments(clanMemberArgument(MEMBER))
            playerExecutorSuspend { player, args ->
                val member = args.clanMember(MEMBER, player)
                player.reply(
                    ClanCommands.changeRole(player.uuid, player.username, member, RoleChange.DEMOTED, player.language())
                )
            }
        })

        withSubcommand(subcommand("kick") {
            withPermission(CorePermissions.Clan.COMMAND_KICK)
            withArguments(clanMemberArgument(MEMBER))
            playerExecutorSuspend { player, args ->
                player.reply(
                    ClanCommands.kick(player.uuid, player.username, args.clanMember(MEMBER, player), player.language())
                )
            }
        })

        withSubcommand(subcommand("discord") {
            withPermission(CorePermissions.Clan.COMMAND_DISCORD)
            withArguments(
                GreedyStringArgument(ClanArgumentNames.LINK)
                    .replaceSuggestions(ArgumentSuggestions.strings(DISCORD_LINK_SUGGESTIONS))
            )
            playerExecutorSuspend { player, args ->
                val link: String by args
                player.reply(ClanCommands.discord(player.uuid, link, player.language()))
            }
        })

        withSubcommand(subcommand("color") {
            withPermission(CorePermissions.Clan.COMMAND_COLOR)

            withSubcommand(subcommand("foreground") {
                withPermission(CorePermissions.Clan.TAG_COLOR_FOREGROUND)
                withArguments(ClanTagColorArgument(COLOR))
                playerExecutorSuspend { player, args ->
                    val color: TextColor by args
                    changeColor(player, ClanTagColor.update { foreground(color) })
                }
            })

            withSubcommand(subcommand("background") {
                withPermission(CorePermissions.Clan.TAG_COLOR_BACKGROUND)
                withArguments(ClanTagColorArgument(COLOR))
                playerExecutorSuspend { player, args ->
                    val color: TextColor by args
                    changeColor(player, ClanTagColor.update { background(color) })
                }
            })

            withSubcommand(subcommand("shadow") {
                withPermission(CorePermissions.Clan.TAG_COLOR_SHADOW)
                withArguments(ClanTagShadowColorArgument(COLOR))
                playerExecutorSuspend { player, args ->
                    val color: ShadowColor by args
                    changeColor(player, ClanTagColor.update { shadow(color) })
                }
            })
        })

        withSubcommand(subcommand("leave") {
            withPermission(CorePermissions.Clan.COMMAND_LEAVE)
            playerExecutorSuspend { player, _ ->
                player.reply(ClanCommands.leave(player.uuid, player.language()) { clanUuid ->
                    playerClickEvent(CONFIRMATION_LIFETIME) { clicked ->
                        handleLeaveClick(clicked, clicked.uuid, clicked.username, clanUuid)
                    }
                })
            }
        })

        withSubcommand(subcommand("delete") {
            withPermission(CorePermissions.Clan.COMMAND_DELETE)
            playerExecutorSuspend { player, _ ->
                player.reply(ClanCommands.delete(player.uuid, player.language()) { clanUuid ->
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
    player.reply(ClanCommands.changeColor(player.uuid, update, player.language()))

/**
 * `/clan chat <message>`, also registered as `/cc <message>` and `/clanchat <message>`.
 */
private fun clanChatCommand(name: String): CommandAPICommand = subcommand(name) {
    withPermission(CorePermissions.Clan.COMMAND_CHAT)
    signedMessageArgument(ClanArgumentNames.MESSAGE)

    playerExecutorSuspend { player, args ->
        val clan = SurfClanApi.findClanByPlayer(player.uuid)
            ?: failCommand(player.translate("clan.common.not-in-clan"))
        val message: SignedMessage by args
        val formatted = formatClanChatMessage(message.message(), prefixedName(player.uuid, player.username))

        sendClanChatMessage(player.uuid, clan, message, formatted)

        val messageData = MessageData(
            message = Component.text(message.message()),
            messageUuid = UUID.randomUUID(),
            sender = player.uuid,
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
    MinestomAdminAction("reload", CorePermissions.Clan.ADMIN_RELOAD, "clan.admin.help.reload") {
        anyExecutorSuspend { sender, _ -> sender.reply(ClanCommands.reload(sender.language())) }
    },
    MinestomAdminAction("invalidatecaches", CorePermissions.Clan.ADMIN_INVALIDATE_CACHES, "clan.admin.help.invalidatecaches") {
        anyExecutorSuspend { sender, _ -> sender.reply(ClanCommands.invalidateCaches(sender.language())) }
    },
    MinestomAdminAction("delete", CorePermissions.Clan.ADMIN_DELETE, "clan.admin.help.delete", "<clan>") {
        withArguments(ClanByTagArgument(CLAN))
        anyExecutorSuspend { sender, args ->
            sender.reply(ClanCommands.adminDelete(args.clan(CLAN, sender), sender.language()))
        }
    },
    MinestomAdminAction(
        "setrole", CorePermissions.Clan.ADMIN_SET_ROLE, "clan.admin.help.setrole", "<clan> <player> <role>"
    ) {
        withArguments(ClanByTagArgument(CLAN), ClanMemberNameArgument(PLAYER, CLAN), ClanRoleArgument(ROLE))
        anyExecutorSuspend { sender, args ->
            val clan = args.clan(CLAN, sender)
            val player: String by args
            val role: ClanMemberRole by args
            sender.reply(ClanAdminCommands.setRole(sender.clanAdminActor(), clan, player, role, sender.language()))
        }
    },
    MinestomAdminAction(
        "transferowner", CorePermissions.Clan.ADMIN_TRANSFER_OWNER, "clan.admin.help.transferowner", "<clan> <player>"
    ) {
        withArguments(ClanByTagArgument(CLAN), ClanMemberNameArgument(PLAYER, CLAN))
        anyExecutorSuspend { sender, args ->
            val clan = args.clan(CLAN, sender)
            val player: String by args
            sender.reply(ClanAdminCommands.transferOwner(sender.clanAdminActor(), clan, player, sender.language()))
        }
    },
    MinestomAdminAction("kick", CorePermissions.Clan.ADMIN_KICK, "clan.admin.help.kick", "<clan> <player>") {
        withArguments(ClanByTagArgument(CLAN), ClanMemberNameArgument(PLAYER, CLAN))
        anyExecutorSuspend { sender, args ->
            val clan = args.clan(CLAN, sender)
            val player: String by args
            sender.reply(ClanAdminCommands.kick(sender.clanAdminActor(), clan, player, sender.language()))
        }
    },
    MinestomAdminAction("add", CorePermissions.Clan.ADMIN_ADD, "clan.admin.help.add", "<clan> <player> [role]") {
        withArguments(ClanByTagArgument(CLAN))
        offlinePlayerArgument(PLAYER)
        withOptionalArguments(ClanRoleArgument(ROLE))
        anyExecutorSuspend { sender, args ->
            val clan = args.clan(CLAN, sender)
            val target = args.get<Deferred<SurfPlayer?>>(PLAYER).await()
                ?: failCommand(sender.translate("common.command.player-not-found"))
            val role = args.getOptional<ClanMemberRole>(ROLE) ?: ClanMemberRole.MEMBER
            sender.reply(
                ClanAdminCommands.add(
                    sender.clanAdminActor(), clan, target.uuid, target.lastKnownNameOrUuid(), role, sender.language()
                )
            )
        }
    },
    MinestomAdminAction(
        "description", CorePermissions.Clan.ADMIN_DESCRIPTION, "clan.admin.help.description", "<set|clear> <clan> [text]"
    ) {
        withSubcommand(subcommand("set") {
            withArguments(ClanByTagArgument(CLAN))
            greedyStringArgument(TEXT)
            anyExecutorSuspend { sender, args ->
                val clan = args.clan(CLAN, sender)
                val text: String by args
                sender.reply(ClanAdminCommands.setDescription(sender.clanAdminActor(), clan, text, sender.language()))
            }
        })
        withSubcommand(subcommand("clear") {
            withArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                val clan = args.clan(CLAN, sender)
                sender.reply(ClanAdminCommands.setDescription(sender.clanAdminActor(), clan, null, sender.language()))
            }
        })
    },
    MinestomAdminAction(
        "discord", CorePermissions.Clan.ADMIN_DISCORD, "clan.admin.help.discord", "<set|clear> <clan> [link]"
    ) {
        withSubcommand(subcommand("set") {
            withArguments(
                ClanByTagArgument(CLAN),
                GreedyStringArgument(ClanArgumentNames.LINK)
                    .replaceSuggestions(ArgumentSuggestions.strings(DISCORD_LINK_SUGGESTIONS - REMOVE_DISCORD_LINK)),
            )
            anyExecutorSuspend { sender, args ->
                val clan = args.clan(CLAN, sender)
                val link: String by args
                sender.reply(ClanAdminCommands.setDiscord(sender.clanAdminActor(), clan, link, sender.language()))
            }
        })
        withSubcommand(subcommand("clear") {
            withArguments(ClanByTagArgument(CLAN))
            anyExecutorSuspend { sender, args ->
                val clan = args.clan(CLAN, sender)
                sender.reply(ClanAdminCommands.setDiscord(sender.clanAdminActor(), clan, null, sender.language()))
            }
        })
    },
    MinestomAdminAction("invites", CorePermissions.Clan.ADMIN_INVITES, "clan.admin.help.invites", "<clan>") {
        withArguments(ClanByTagArgument(CLAN))
        anyExecutorSuspend { sender, args ->
            sender.reply(ClanAdminCommands.invites(args.clan(CLAN, sender), sender.language()))
        }
    },
    MinestomAdminAction(
        "revokeinvite", CorePermissions.Clan.ADMIN_REVOKE_INVITE, "clan.admin.help.revokeinvite", "<clan> <player>"
    ) {
        withArguments(ClanByTagArgument(CLAN), ClanInviteeNameArgument(PLAYER, CLAN))
        anyExecutorSuspend { sender, args ->
            val clan = args.clan(CLAN, sender)
            val player: String by args
            sender.reply(ClanAdminCommands.revokeInvite(sender.clanAdminActor(), clan, player, sender.language()))
        }
    },
)

/** The sender as the actor of a clan admin action, without a uuid for the console. */
private fun CommandSender.clanAdminActor() = when (this) {
    is Player -> ClanAdminActor(username, uuid)
    else -> ClanAdminActor("Console", null)
}
