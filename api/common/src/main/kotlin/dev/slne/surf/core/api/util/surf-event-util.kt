package dev.slne.surf.core.api.util

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.event.SurfEvent

inline fun <reified T : SurfEvent> SurfCoreApi.subscribe(noinline handler: (T) -> Unit) {
    subscribe(T::class) { event ->
        handler(event as T)
    }
}
