package dev.slne.surf.core.core.client.tab.entry

import java.lang.ref.WeakReference
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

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

    /**
     * Whether showing this entry after [previous] has to apply the order again: the first entry of
     * a player, a changed order, or a new session of the player.
     */
    fun changesOrderOf(previous: ShownEntry?): Boolean {
        return previous == null || order != previous.order || audience.get() !== previous.audience.get()
    }
}
