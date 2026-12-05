package dev.slne.surf.core.core.client.tab.platform

import net.kyori.adventure.text.Component

/**
 * A player on this server as the shared tablist logic sees them.
 */
interface TabPlayer : TabViewer {

    /**
     * The player's account name, the part of [baseName] that friend highlighting marks in bold.
     */
    val username: String

    /**
     * The name this player's tablist entry is built from.
     *
     * Deliberately platform-specific: Paper uses the player's display name (which the tab feature
     * sets to the LuckPerms-prefixed name, and which other plugins may override), Minestom has no
     * display-name convention and builds the prefixed name directly.
     */
    fun baseName(): Component

    /**
     * Reads [baseName] on the owning entity context when the platform requires it.
     */
    suspend fun baseNameSnapshot(): Component

    /**
     * Sorts this player's tablist entry by [order] for everyone, where a higher order comes first.
     * [order] is never negative (see [dev.slne.surf.core.core.client.tab.entry.TabOrder.listed]). The name is not touched: it is chosen per viewer through [showTabEntryOf].
     */
    suspend fun showTabOrder(order: Int)

    /**
     * Whether this player has [target] in their tab list, which a vanished [target] is not for
     * viewers who may not see them.
     */
    fun canSee(target: TabPlayer): Boolean

    /**
     * Shows [name] as the tablist entry of [target] to this player only, until the next call for
     * [target] reaches this player.
     */
    suspend fun showTabEntryOf(target: TabPlayer, name: Component)
}
