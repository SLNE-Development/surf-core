package dev.slne.surf.core.api.player.history.name

import kotlinx.serialization.Serializable

@Serializable
data class NameHistory(
    val entries: List<NameHistoryEntry>
) {
    fun getCurrentName(): String? {
        return entries.maxByOrNull { it.lastSeen }?.name
    }
}
