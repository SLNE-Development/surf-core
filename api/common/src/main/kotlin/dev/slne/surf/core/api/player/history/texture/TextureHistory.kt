package dev.slne.surf.core.api.player.history.texture

import kotlinx.serialization.Serializable

@Serializable
public data class TextureHistory(
    val entries: List<TextureHistoryEntry>
) {
    public fun getCurrentTexture(): TextureHistoryEntry? = entries.maxByOrNull { it.lastSeen }
}
