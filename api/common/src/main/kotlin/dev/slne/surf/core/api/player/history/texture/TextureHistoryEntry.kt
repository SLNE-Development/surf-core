package dev.slne.surf.core.api.player.history.texture

import java.time.OffsetDateTime
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

@Serializable
public data class TextureHistoryEntry(
    val hash: String,
    val texture: String,
    val signature: String,
    val lastSeen: @Contextual OffsetDateTime
)
