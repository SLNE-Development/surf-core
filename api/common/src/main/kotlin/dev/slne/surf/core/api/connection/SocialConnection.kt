package dev.slne.surf.core.api.connection

import kotlinx.serialization.Serializable

@Serializable
abstract class SocialConnection(
    val userName: String
)
