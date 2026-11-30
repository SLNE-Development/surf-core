package dev.slne.surf.core.core.client.settings.command

import dev.slne.surf.core.core.client.command.CommandHelp
import dev.slne.surf.core.core.client.command.HelpEntry
import dev.slne.surf.core.core.common.permission.CorePermissions

/**
 * The help `/settings help` shows, the same on every platform. `/settings` alone opens the menu.
 */
val settingsCommandHelp = CommandHelp(
    "Einstellungen",
    listOf(
        HelpEntry("/settings", "Öffnet das Einstellungsmenü", CorePermissions.Settings.COMMAND_SETTINGS),
        HelpEntry("/settings toggle <einstellung> [an|aus]", "Schaltet eine Einstellung um", CorePermissions.Settings.COMMAND_TOGGLE),
        HelpEntry("/settings info <einstellung>", "Zeigt den Wert einer Einstellung", CorePermissions.Settings.COMMAND_INFO),
    )
)
