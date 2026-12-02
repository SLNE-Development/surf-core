package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.core.core.client.command.CommandHelp
import dev.slne.surf.core.core.client.command.HelpEntry
import dev.slne.surf.core.core.common.permission.CorePermissions

/**
 * The help `/friend` shows, the same on every platform. Title and descriptions are translation
 * keys (`friends.help.*`).
 */
val friendCommandHelp = CommandHelp(
    "friends.help.title",
    listOf(
        HelpEntry("/friend add <player>", "friends.help.add", CorePermissions.Friends.COMMAND_ADD),
        HelpEntry("/friend list [page]", "friends.help.list", CorePermissions.Friends.COMMAND_LIST),
        HelpEntry("/friend info <friend>", "friends.help.info", CorePermissions.Friends.COMMAND_INFO),
        HelpEntry("/friend remove <friend>", "friends.help.remove", CorePermissions.Friends.COMMAND_REMOVE),
        HelpEntry("/friend requests [page]", "friends.help.requests", CorePermissions.Friends.COMMAND_REQUESTS),
        HelpEntry("/friend accept <player>", "friends.help.accept", CorePermissions.Friends.COMMAND_ACCEPT),
        HelpEntry("/friend deny <player>", "friends.help.deny", CorePermissions.Friends.COMMAND_DENY),
        HelpEntry("/friend revoke <player>", "friends.help.revoke", CorePermissions.Friends.COMMAND_REVOKE),
    )
)
