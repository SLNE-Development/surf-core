package dev.slne.surf.core.velocity.connection.config

import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The connection feature's config, stored in the config store as feature `connection`.
 * Credentials are not part of it, see [ConnectionSecrets].
 */
@ConfigSerializable
data class SocialConfig(
    val twitchClientId: String = "",
    val discordClientId: String = "",
    val accountLinkingPage: String = "https://auth.castcrafter.de/account?tabs=accounts",
    val minecraftLinkEndpoint: String = "https://auth.castcrafter.de/api/minecraft-link",
)
