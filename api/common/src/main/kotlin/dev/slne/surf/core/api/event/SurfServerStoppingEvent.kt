package dev.slne.surf.core.api.event

import kotlinx.serialization.Serializable

@Serializable
data class SurfServerStoppingEvent(
    val serverName: String
) : SurfEvent
