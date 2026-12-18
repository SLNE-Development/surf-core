package dev.slne.surf.core.api.connection.impl

import dev.slne.surf.core.api.connection.SocialConnection
import kotlinx.serialization.Serializable

@Serializable
public data class DiscordConnection(
    val discordName: String,
    val discordId: Long
) : SocialConnection(discordName)
