package dev.slne.surf.core.core.client.vanish

import java.util.*
import java.util.concurrent.ConcurrentHashMap

/**
 * Which players each viewer on this server currently has hidden, for platforms that hide players
 * themselves instead of asking the server software (Minestom, see `MinestomVanishVisibility`).
 *
 * This is the state that was applied (the entity despawned, the tab list entry removed), not the
 * rule: [update] compares it with a new decision of [PlayerVisibility.canSee] and says what has to
 * be sent, so every change is sent exactly once, however often the rule is evaluated.
 */
class HiddenPlayers {
    /** What [update] found for one viewer and target. */
    enum class Change {
        /** The target was shown and is hidden now: despawn it and remove its tab list entry. */
        HIDE,

        /** The target was hidden and is shown now: add its tab list entry and spawn it. */
        SHOW,
    }

    /** Per viewer: the targets hidden from them. */
    private val hidden = ConcurrentHashMap<UUID, MutableSet<UUID>>()

    /** Whether [target] is hidden from [viewer]; a viewer never hides themself. */
    fun isHidden(viewer: UUID, target: UUID): Boolean = hidden[viewer]?.contains(target) == true

    /** Whether [viewer] has any player hidden, a cheap check for hot paths (every packet). */
    fun hidesAny(viewer: UUID): Boolean = hidden[viewer]?.isNotEmpty() == true

    /**
     * Records whether [target] is to be [visible] to [viewer] and returns what changed, `null` if
     * nothing did.
     */
    fun update(viewer: UUID, target: UUID, visible: Boolean): Change? {
        if (viewer == target) return null

        return if (visible) {
            if (hidden[viewer]?.remove(target) == true) Change.SHOW else null
        } else {
            if (hidden.computeIfAbsent(viewer) { ConcurrentHashMap.newKeySet() }.add(target)) Change.HIDE else null
        }
    }

    /**
     * Forgets the viewer [viewer] after they left. Their uuid stays in the sets of other viewers until
     * they join again and [update] is called for them, so packets about their leave (removing their
     * tab list entry) still go only to viewers who saw them.
     */
    fun forgetViewer(viewer: UUID) {
        hidden.remove(viewer)
    }

    /** Forgets everything, e.g. when the feature hiding players is disabled. */
    fun clear() {
        hidden.clear()
    }
}
