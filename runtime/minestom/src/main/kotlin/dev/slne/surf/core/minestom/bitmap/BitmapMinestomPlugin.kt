package dev.slne.surf.core.minestom.bitmap

import dev.slne.surf.api.minestom.plugin.SurfMinestomPlugin
import dev.slne.surf.core.minestom.bitmap.command.lettergenCommand

object BitmapMinestomPlugin : SurfMinestomPlugin() {
    override suspend fun onEnable() {
        lettergenCommand()
    }
}
