package dev.slne.surf.core.core.client.playtime.permission

/**
 * Every permission node of the playtime feature, the same on every platform.
 *
 * See docs/command-conventions.md for the scheme.
 */
object PlaytimePermissions {
    private const val ADMIN = "surf.core.admin.playtime"

    // Player commands (/playtime, /pt)
    const val COMMAND_PLAYTIME = "surf.core.command.playtime"

    /** Lets `/playtime <spieler>` show the playtime of other players. */
    const val OTHERS = "surf.core.playtime.others"

    // Admin actions (/surfcore playtime ...)
    const val ADMIN_RELOAD = "$ADMIN.reload"
    const val ADMIN_RECALCULATE = "$ADMIN.recalculate"
    const val ADMIN_PAUSE = "$ADMIN.pause"
}
