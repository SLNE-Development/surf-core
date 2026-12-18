package dev.slne.surf.core.api.player.history.name

import kotlinx.serialization.Serializable

@Serializable
public data class NameHistory(
    val entries: List<NameHistoryEntry>
) {
    public fun getCurrentName(): String? {
        return entries.maxByOrNull { it.lastSeen }?.name
    }

    /** The name the player joined with most recently, `null` if none is recorded. */
    val latest: NameHistoryEntry? get() = entries.maxByOrNull { it.lastSeen }

    /** Whether the player ever joined with [name] (ignoring case). */
    public operator fun contains(name: String): Boolean = entries.any { it.name.equals(name, ignoreCase = true) }
}
