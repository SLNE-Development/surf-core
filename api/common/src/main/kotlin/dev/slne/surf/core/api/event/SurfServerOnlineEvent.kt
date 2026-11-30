package dev.slne.surf.core.api.event

import kotlinx.serialization.Serializable

@Serializable
data class SurfServerOnlineEvent(
    val serverName: String
) : SurfEvent
