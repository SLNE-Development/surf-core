package dev.slne.surf.core.core.client.chat.command

import dev.slne.surf.core.core.client.command.CommandHelp
import dev.slne.surf.core.core.client.command.HelpEntry
import dev.slne.surf.core.core.common.permission.CorePermissions

/**
 * The help `/ignore` shows, the same on every platform.
 */
val ignoreCommandHelp = CommandHelp(
    "chat.help.ignore.title",
    listOf(
        HelpEntry("/ignore add <player>", "chat.help.ignore.add", CorePermissions.Chat.COMMAND_IGNORE_ADD),
        HelpEntry("/ignore remove <player>", "chat.help.ignore.remove", CorePermissions.Chat.COMMAND_IGNORE_REMOVE),
        HelpEntry("/ignore list [page]", "chat.help.ignore.list", CorePermissions.Chat.COMMAND_IGNORE_LIST),
    )
)

/**
 * The help `/surfcore chat spy` shows, the same on every platform.
 */
val spyCommandHelp = CommandHelp(
    "chat.help.spy.title",
    listOf(
        HelpEntry("/surfcore chat spy add <player>", "chat.help.spy.add"),
        HelpEntry("/surfcore chat spy remove <player>", "chat.help.spy.remove"),
        HelpEntry("/surfcore chat spy clear", "chat.help.spy.clear"),
    )
)

/**
 * The help `/surfcore chat slowchat` shows, the same on every platform.
 */
val slowChatCommandHelp = CommandHelp(
    "chat.help.slowchat.title",
    listOf(
        HelpEntry("/surfcore chat slowchat info", "chat.help.slowchat.info"),
        HelpEntry("/surfcore chat slowchat toggle [on|off]", "chat.help.slowchat.toggle"),
    )
)
