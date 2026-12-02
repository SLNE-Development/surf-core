package dev.slne.surf.player.core.client.tab.entry

import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import java.lang.ref.WeakReference

/**
 * The tab list entry last shown for a player, kept to suppress identical updates.
 *
 * [friendName] is the same entry with the player's name in bold, which viewers who highlight the
 * player as a friend see instead of [name]. It derives from the same inputs as [name], so it takes
 * no part in [sameAs].
 */
internal class ShownEntry(
    audience: Audience,
    val name: Component,
    val order: Int,
    val friendName: Component = name
) {
    private val audience = WeakReference(audience)

    fun sameAs(other: ShownEntry): Boolean {
        return audience.get() === other.audience.get() && name == other.name && order == other.order
    }
}
