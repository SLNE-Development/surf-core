package dev.slne.surf.core.core.common.config

import kotlinx.serialization.Serializable

/**
 * One row of `config_entries`: the [value] (JSON text) of the dot-separated [key] of [feature] in
 * [scope] (`global`, `category:<c>` or `server:<s>`).
 *
 * [updatedBy] is the name of whoever set it, [DEFAULT_AUTHOR] for a seeded default.
 */
@Serializable
data class ConfigEntry(
    val feature: String,
    val scope: String,
    val key: String,
    val value: String,
    val updatedAt: Long = 0,
    val updatedBy: String = DEFAULT_AUTHOR,
) {
    /**
     * A global entry seeded from a feature's defaults and never edited: shown in the store, but
     * not applied (every server uses its own defaults, see [ConfigTree.resolve]).
     */
    val isSeededDefault: Boolean get() = scope == ConfigScope.Global.key && updatedBy == DEFAULT_AUTHOR

    companion object {
        /** [updatedBy] of entries seeded from a feature's defaults. */
        const val DEFAULT_AUTHOR = "default"
    }
}
