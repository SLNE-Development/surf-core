package dev.slne.surf.core.api.event

import kotlinx.serialization.Serializable

@Serializable
sealed interface CancellableSurfEvent : SurfEvent {
    var isCancelled: Boolean

    fun cancel() {
        isCancelled = true
    }
}