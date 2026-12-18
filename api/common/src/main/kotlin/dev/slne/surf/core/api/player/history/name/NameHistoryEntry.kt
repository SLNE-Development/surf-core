package dev.slne.surf.core.api.player.history.name

import java.time.OffsetDateTime
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

@Serializable
public data class NameHistoryEntry(
    val name: String,
    val lastSeen: @Contextual OffsetDateTime
)
