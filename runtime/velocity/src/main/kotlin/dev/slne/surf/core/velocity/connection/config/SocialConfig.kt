package dev.slne.surf.core.velocity.connection.config

import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class SocialConfig(
    val twitchClientId: String = "",
    val discordClientId: String = "",
    val encryptionSecret: String = "",
    val minecraftAuthToken: String = ""
)
