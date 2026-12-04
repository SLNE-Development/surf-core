package dev.slne.surf.core.api.bitmap.head.session

import kotlinx.serialization.Serializable

@Serializable
public data class PlayerSession(
    val id: String,
    val name: String,
    val properties: List<PlayerSessionProperty>,
)