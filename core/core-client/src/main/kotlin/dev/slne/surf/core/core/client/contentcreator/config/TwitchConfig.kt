package dev.slne.surf.core.core.client.contentcreator.config

import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class TwitchConfig(
    val clientId: String = "",
    val clientSecret: String = ""
)
