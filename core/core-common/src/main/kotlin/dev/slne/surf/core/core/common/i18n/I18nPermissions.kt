package dev.slne.surf.core.core.common.i18n

/**
 * The permissions of `/surfcore i18n` and `/surfcorevelocity i18n`.
 *
 * Plain constants until the permission registry (plan §8) lands; then they move into it.
 */
object I18nPermissions {
    /** `/surfcore i18n reload`: every server loads all texts again. */
    const val ADMIN_RELOAD = "surf.core.admin.i18n.reload"

    /** `/surfcore i18n set <language> <key> <text>`: changes a text on every server. */
    const val ADMIN_SET = "surf.core.admin.i18n.set"
}
