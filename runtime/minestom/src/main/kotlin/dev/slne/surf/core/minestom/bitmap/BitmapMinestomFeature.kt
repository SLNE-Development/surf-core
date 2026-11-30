package dev.slne.surf.core.minestom.bitmap

import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.bitmap.command.lettergenCommand

/**
 * The former surf-bitmap-provider Minestom plugin: `/lettergen`. The bitmap API itself lives in
 * surf-core-api-common (`dev.slne.surf.core.api.bitmap`).
 */
object BitmapMinestomFeature : MinestomFeature {
    override val id = "bitmap"
    override val switchable = true

    override suspend fun onEnable() {
        lettergenCommand()
    }
}
