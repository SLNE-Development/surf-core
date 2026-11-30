package dev.slne.surf.core.core.client.minimap.permission

/**
 * Every permission node of the minimap feature, the same on every platform.
 */
object MinimapPermissions {
    private const val ADMIN = "surf.core.admin.minimap"

    // Admin actions (/surfcore minimap ...)
    const val ADMIN_RELOAD = "$ADMIN.reload"
    const val ADMIN_INFO = "$ADMIN.info"
}
