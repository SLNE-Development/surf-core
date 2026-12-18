package dev.slne.surf.core.api.connection

import kotlinx.serialization.Serializable

@Serializable
public abstract class SocialConnection(
    public val userName: String
)
