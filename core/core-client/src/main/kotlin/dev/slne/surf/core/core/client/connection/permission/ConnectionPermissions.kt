package dev.slne.surf.core.core.client.connection.permission

/**
 * Every permission node of the connection feature (Discord/Twitch account linking).
 *
 * See docs/command-conventions.md for the scheme.
 */
object ConnectionPermissions {
    private const val ADMIN = "surf.core.admin.connection"

    // Player commands (/link, /unlink)
    const val COMMAND_LINK = "surf.core.command.link"
    const val COMMAND_UNLINK = "surf.core.command.unlink"

    // Admin actions (/surfcorevelocity connection ...)
    const val ADMIN_RELOAD = "$ADMIN.reload"
    const val ADMIN_LOOKUP = "$ADMIN.lookup"
}
