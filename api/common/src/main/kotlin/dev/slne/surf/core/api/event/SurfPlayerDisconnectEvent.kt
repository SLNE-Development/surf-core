package dev.slne.surf.core.api.event

import dev.slne.surf.core.api.player.SurfPlayer
import kotlinx.serialization.Serializable

@Serializable
data class SurfPlayerDisconnectEvent(
    override val player: SurfPlayer
) : SurfPlayerEvent
