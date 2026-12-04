package dev.slne.surf.core.core.client.tab.entry

import java.util.*
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.text.Component

/**
 * The outcome of looking up the clan tag of a player for their tab list entry.
 */
internal sealed interface ClanLookup {

    /** The lookup answered: [tag] is the tag to show, `null` if the player shows none. */
    class Resolved(val tag: Component?) : ClanLookup

    /** The lookup failed or timed out; nothing is known about the tag. */
    data object Failed : ClanLookup
}

/**
 * Remembers the clan tag last resolved for each player, so a re-render can show the entry with that
 * tag right away instead of first without any tag and then with it again.
 *
 * Only the very first render of a player (nothing remembered yet) is shown in two steps: without a
 * tag at once, then with the tag once the lookup answered. Later renders show the remembered tag at
 * once and are shown a second time only if the lookup answers with a different tag. A failed lookup
 * keeps what was shown.
 *
 * @param lookup looks up the current clan tag of a player
 */
internal class ClanTags(private val lookup: suspend (UUID) -> ClanLookup) {

    private class Known(val tag: Component?)

    private val known = ConcurrentHashMap<UUID, Known>()

    /**
     * Shows the entry of [uuid] through [show], which is called with the clan tag to put into it:
     * once with the remembered tag (`null` on the first render), and a second time only if the
     * lookup brought a different tag.
     *
     * @param stillHere whether [uuid] is still on this server; checked after the lookup, so that a
     * player who left while it ran is not remembered again after [forget]
     */
    suspend fun render(uuid: UUID, stillHere: () -> Boolean, show: suspend (Component?) -> Unit) {
        val before = known[uuid]
        show(before?.tag)

        val resolved = lookup(uuid) as? ClanLookup.Resolved ?: return
        if (before != null && before.tag == resolved.tag) return

        val now = Known(resolved.tag)
        known[uuid] = now
        if (!stillHere()) {
            known.remove(uuid, now)
            return
        }

        if (resolved.tag != before?.tag) show(resolved.tag)
    }

    /** Forgets the tag of [uuid], because they left. */
    fun forget(uuid: UUID) {
        known.remove(uuid)
    }
}
