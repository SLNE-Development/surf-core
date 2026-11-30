package dev.slne.surf.core.core.client.settings.permission

/**
 * Every permission node of the settings feature, the same on every platform.
 *
 * See docs/command-conventions.md for the scheme.
 */
object SettingsPermissions {
    private const val COMMAND = "surf.core.command.settings"
    private const val ADMIN = "surf.core.admin.settings"

    // Player commands (/settings ...)
    const val COMMAND_SETTINGS = COMMAND
    const val COMMAND_TOGGLE = "$COMMAND.toggle"
    const val COMMAND_INFO = "$COMMAND.info"

    // Admin actions (/surfcore settings ...)
    const val ADMIN_REFRESH = "$ADMIN.refresh"
    const val ADMIN_LIST = "$ADMIN.list"
}
