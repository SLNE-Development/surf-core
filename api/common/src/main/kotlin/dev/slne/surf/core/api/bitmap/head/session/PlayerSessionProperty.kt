package dev.slne.surf.core.api.bitmap.head.session

import kotlinx.serialization.Serializable

@Serializable
public data class PlayerSessionProperty(
    val name: String,
    val value: String,
)