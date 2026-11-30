package dev.slne.surf.core.paper.bitmap

import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.bitmap.command.lettergenCommand

/**
 * The former surf-bitmap-provider Paper plugin: `/lettergen`. The bitmap API itself lives in
 * surf-core-api-common (`dev.slne.surf.core.api.bitmap`).
 */
object PaperBitmapFeature : PaperFeature {
    override val name = "bitmap"
    override val switchable = true

    override suspend fun onEnable() {
        lettergenCommand()
    }
}
