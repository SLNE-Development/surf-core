package dev.slne.surf.core.api.util

import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.SurfPlayer

inline fun SurfPlayer.sendText(text: SurfComponentBuilder.() -> Unit) {
    SurfCoreApi.sendText(this, SurfComponentBuilder(text))
}