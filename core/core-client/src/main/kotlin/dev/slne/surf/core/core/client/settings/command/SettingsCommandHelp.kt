package dev.slne.surf.core.core.client.settings.command

import dev.slne.surf.core.core.client.command.CommandHelp
import dev.slne.surf.core.core.client.command.HelpEntry
import dev.slne.surf.core.core.common.permission.CorePermissions

/**
 * The help `/settings help` shows, the same on every platform. `/settings` alone opens the menu.
 */
val settingsCommandHelp = CommandHelp(
    "settings.help.title",
    listOf(
        HelpEntry("/settings", "settings.help.open", CorePermissions.Settings.COMMAND_SETTINGS),
        HelpEntry("/settings toggle <setting> [on|off]", "settings.help.toggle", CorePermissions.Settings.COMMAND_TOGGLE),
        HelpEntry("/settings info <setting>", "settings.help.info", CorePermissions.Settings.COMMAND_INFO),
    )
)
