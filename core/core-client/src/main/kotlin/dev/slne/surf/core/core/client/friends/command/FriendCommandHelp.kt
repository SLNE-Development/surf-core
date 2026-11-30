package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.core.core.client.command.CommandHelp
import dev.slne.surf.core.core.client.command.HelpEntry
import dev.slne.surf.core.core.common.permission.CorePermissions

/**
 * The help `/friend` shows, the same on every platform.
 */
val friendCommandHelp = CommandHelp(
    "Freunde",
    listOf(
        HelpEntry("/friend add <spieler>", "Sendet eine Freundschaftsanfrage", CorePermissions.Friends.COMMAND_ADD),
        HelpEntry("/friend list [seite]", "Zeigt deine Freunde", CorePermissions.Friends.COMMAND_LIST),
        HelpEntry("/friend info <freund>", "Zeigt Informationen über einen Freund", CorePermissions.Friends.COMMAND_INFO),
        HelpEntry("/friend remove <freund>", "Beendet eine Freundschaft", CorePermissions.Friends.COMMAND_REMOVE),
        HelpEntry("/friend requests [seite]", "Zeigt deine offenen Freundschaftsanfragen", CorePermissions.Friends.COMMAND_REQUESTS),
        HelpEntry("/friend accept <spieler>", "Nimmt eine Freundschaftsanfrage an", CorePermissions.Friends.COMMAND_ACCEPT),
        HelpEntry("/friend deny <spieler>", "Lehnt eine Freundschaftsanfrage ab", CorePermissions.Friends.COMMAND_DENY),
        HelpEntry("/friend revoke <spieler>", "Zieht eine gesendete Freundschaftsanfrage zurück", CorePermissions.Friends.COMMAND_REVOKE),
    )
)
