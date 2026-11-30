package dev.slne.surf.core.api.event

import dev.slne.surf.core.api.player.SurfPlayer
import kotlinx.serialization.Serializable

@Serializable
sealed interface CancellableSurfPlayerEvent : CancellableSurfEvent {
    val player: SurfPlayer
}