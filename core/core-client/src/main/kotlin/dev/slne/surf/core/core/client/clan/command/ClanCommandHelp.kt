package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.core.core.client.command.CommandHelp
import dev.slne.surf.core.core.client.command.HelpEntry
import dev.slne.surf.core.core.common.permission.CorePermissions

/**
 * The help `/clan` shows, the same on every platform.
 */
val clanCommandHelp = CommandHelp(
    "Clans",
    listOf(
        HelpEntry("/clan create <name> <tag>", "Gründet einen Clan", CorePermissions.Clan.COMMAND_CREATE),
        HelpEntry("/clan info [clan]", "Zeigt Informationen über einen Clan", CorePermissions.Clan.COMMAND_INFO),
        HelpEntry("/clan whois <spieler>", "Zeigt, in welchem Clan ein Spieler ist", CorePermissions.Clan.COMMAND_WHOIS),
        HelpEntry("/clan list [seite]", "Zeigt alle Clans", CorePermissions.Clan.COMMAND_LIST),
        HelpEntry("/clan members [clan]","Zeigt die Mitglieder eines Clans", CorePermissions.Clan.COMMAND_MEMBERS),
        HelpEntry("/clan chat <nachricht>", "Schreibt in den Clan-Chat (kurz: /cc, /clanchat)", CorePermissions.Clan.COMMAND_CHAT),
        HelpEntry("/clan invite <spieler>", "Lädt einen Spieler in deinen Clan ein", CorePermissions.Clan.COMMAND_INVITE),
        HelpEntry("/clan revoke <spieler>", "Zieht eine Einladung zurück", CorePermissions.Clan.COMMAND_REVOKE),
        HelpEntry("/clan accept <clan>", "Nimmt eine Einladung an", CorePermissions.Clan.COMMAND_ACCEPT),
        HelpEntry("/clan deny <clan>", "Lehnt eine Einladung ab", CorePermissions.Clan.COMMAND_DENY),
        HelpEntry("/clan promote <mitglied>", "Befördert ein Mitglied", CorePermissions.Clan.COMMAND_PROMOTE),
        HelpEntry("/clan demote <mitglied>", "Stuft ein Mitglied herab", CorePermissions.Clan.COMMAND_DEMOTE),
        HelpEntry("/clan kick <mitglied>", "Wirft ein Mitglied aus dem Clan", CorePermissions.Clan.COMMAND_KICK),
        HelpEntry("/clan discord <link|remove>", "Setzt oder entfernt den Discord-Link", CorePermissions.Clan.COMMAND_DISCORD),
        HelpEntry("/clan color <foreground|background|shadow> <farbe>", "Ändert die Farbe des Clan-Tags", CorePermissions.Clan.COMMAND_COLOR),
        HelpEntry("/clan leave", "Verlässt deinen Clan", CorePermissions.Clan.COMMAND_LEAVE),
        HelpEntry("/clan delete", "Löst deinen Clan auf", CorePermissions.Clan.COMMAND_DELETE),
    )
)
