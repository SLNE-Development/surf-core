package dev.slne.surf.core.core.client.tab.entry

import java.lang.ref.WeakReference
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/**
 * The tab list entry last shown for a player, kept to suppress identical updates.
 */
internal class ShownEntry(audience: Audience, val name: Component, val order: Int) {
    private val audience = WeakReference(audience)

    fun sameAs(other: ShownEntry): Boolean {
        return audience.get() === other.audience.get() && name == other.name && order == other.order
    }
}
