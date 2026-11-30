package dev.slne.surf.core.core.client.contentcreator.permission

/**
 * Every permission node of the content creator feature, the same on every platform.
 */
object ContentCreatorPermissions {
    private const val ADMIN = "surf.core.admin.contentcreator"

    // Admin actions (/surfcore contentcreator ...)
    const val ADMIN_RELOAD = "$ADMIN.reload"
    const val ADMIN_DEBUG = "$ADMIN.debug"
}
