package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.core.core.client.command.CommandHelp
import dev.slne.surf.core.core.client.command.HelpEntry
import dev.slne.surf.core.core.common.permission.CorePermissions

/**
 * The help `/clan` shows, the same on every platform. Title and descriptions are translation keys
 * (`clan.help.*`).
 */
val clanCommandHelp = CommandHelp(
    "clan.help.title",
    listOf(
        HelpEntry("/clan create <name> <tag>", "clan.help.create", CorePermissions.Clan.COMMAND_CREATE),
        HelpEntry("/clan info [clan]", "clan.help.info", CorePermissions.Clan.COMMAND_INFO),
        HelpEntry("/clan whois <player>", "clan.help.whois", CorePermissions.Clan.COMMAND_WHOIS),
        HelpEntry("/clan list [page]", "clan.help.list", CorePermissions.Clan.COMMAND_LIST),
        HelpEntry("/clan members [clan]", "clan.help.members", CorePermissions.Clan.COMMAND_MEMBERS),
        HelpEntry("/clan chat <message>", "clan.help.chat", CorePermissions.Clan.COMMAND_CHAT),
        HelpEntry("/clan invite <player>", "clan.help.invite", CorePermissions.Clan.COMMAND_INVITE),
        HelpEntry("/clan revoke <player>", "clan.help.revoke", CorePermissions.Clan.COMMAND_REVOKE),
        HelpEntry("/clan accept <clan>", "clan.help.accept", CorePermissions.Clan.COMMAND_ACCEPT),
        HelpEntry("/clan deny <clan>", "clan.help.deny", CorePermissions.Clan.COMMAND_DENY),
        HelpEntry("/clan promote <member>", "clan.help.promote", CorePermissions.Clan.COMMAND_PROMOTE),
        HelpEntry("/clan demote <member>", "clan.help.demote", CorePermissions.Clan.COMMAND_DEMOTE),
        HelpEntry("/clan kick <member>", "clan.help.kick", CorePermissions.Clan.COMMAND_KICK),
        HelpEntry("/clan discord <link|remove>", "clan.help.discord", CorePermissions.Clan.COMMAND_DISCORD),
        HelpEntry(
            "/clan color <foreground|background|shadow> <color>", "clan.help.color", CorePermissions.Clan.COMMAND_COLOR
        ),
        HelpEntry("/clan leave", "clan.help.leave", CorePermissions.Clan.COMMAND_LEAVE),
        HelpEntry("/clan delete", "clan.help.delete", CorePermissions.Clan.COMMAND_DELETE),
    )
)

/** Argument node names of `/clan`, the same on every platform. */
object ClanArgumentNames {
    const val PLAYER = "player"
    const val MEMBER = "member"
    const val CLAN = "clan"
    const val COLOR = "color"
    const val MESSAGE = "message"
    const val LINK = "link"
}
