package dev.slne.surf.core.api.bitmap.head.session

import kotlinx.serialization.Serializable

@Serializable
data class PlayerSessionProperty(
    val name: String,
    val value: String,
)