package dev.slne.surf.core.core.common.server.config

import dev.slne.surf.api.core.serializer.java.uuid.SerializableUUID
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

@ConfigSerializable
data class SurfServerConfig(
    val serverName: String = "unknown",
    val serverDisplayName: String = "unknown",
    val serverCategory: String = "unknown",
    val serverUuid: SerializableUUID = SerializableUUID.randomUUID(),
    @param:Comment(
        "Paper only: true runs this server without a proxy in front (e.g. a build server). The server " +
                "then registers joining players itself instead of waiting for Velocity, and network actions " +
                "that need the proxy (server switch, transfer, /send, /hub) answer with a message instead."
    )
    val standalone: Boolean = false,
)
