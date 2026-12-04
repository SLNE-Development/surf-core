package dev.slne.surf.core.api.bitmap.head.texture

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
public data class TexturesProperty(
    @SerialName("SKIN")
    val skin: TextureProperty? = null,

    @SerialName("CAPE")
    val cape: TextureProperty? = null,
)