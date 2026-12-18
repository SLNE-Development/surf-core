package dev.slne.surf.core.api.bitmap.head.texture

import kotlinx.serialization.Serializable

@Serializable
public data class TextureProperty(
    val url: String,
    val metadata: TexturePropertyMetadata? = null
)