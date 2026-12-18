package dev.slne.surf.core.api.bitmap.head

import com.github.benmanes.caffeine.cache.Caffeine
import com.sksamuel.aedile.core.asLoadingCache
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.bitmap.head.image.getFirstHeadPixelsFromImage
import dev.slne.surf.core.api.bitmap.head.image.getImageFromUrl
import dev.slne.surf.core.api.bitmap.head.image.getSecondHeadPixelsFromImage
import dev.slne.surf.core.api.bitmap.head.texture.decodeTextureString
import dev.slne.surf.core.api.bitmap.head.texture.getTextureStringByUuid
import dev.slne.surf.core.api.bitmap.utils.Pixels
import dev.slne.surf.core.api.bitmap.utils.calculateGlyphSpacing
import java.awt.Image
import java.net.URI
import java.net.URL
import java.util.*
import java.util.concurrent.TimeUnit
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor

/**
 * The skin drawn for accounts that have none (or whose profile carries no skin): the default skin.
 */
internal const val DEFAULT_SKIN_URL =
    "https://textures.minecraft.net/texture/e5290797345e361e4aa8279086a78e24902e17ecf5520920fe921874360bdf4c"

/**
 * Heads by player, bounded and refreshed after a while so changed skins show up and the cache does
 * not grow with every player ever asked for. A failed load is not cached.
 */
private val headPixelCache =
    Caffeine.newBuilder()
        .maximumSize(1_000)
        .expireAfterWrite(30, TimeUnit.MINUTES)
        .asLoadingCache<UUID, HeadResponse> { uuid ->
            loadHead(uuid, ::getTextureStringByUuid, ::getImageFromUrl)
        }

/**
 * Loads the head of [uuid]: its skin from [textures] (the profile's textures property), or the
 * default skin if the account has no textures or no skin, read through [image].
 */
internal suspend fun loadHead(
    uuid: UUID,
    textures: suspend (UUID) -> String?,
    image: suspend (URL) -> Image,
): HeadResponse {
    val skinUrl = textures(uuid)?.let { decodeTextureString(it).textures.skin?.url } ?: DEFAULT_SKIN_URL
    val skinImage = image(URI.create(skinUrl).toURL())

    return HeadResponse(getFirstHeadPixelsFromImage(skinImage), getSecondHeadPixelsFromImage(skinImage))
}

public fun composeHead(rows: List<Component>, text: List<Component> = listOf()): Component = buildText {
    rows.forEachIndexed { i, row ->
        if (i > 0) {
            appendNewline()
        }

        append(row)

        val textComponent = text.getOrNull(i)

        if (textComponent != null) {
            append(textComponent)
        }
    }
}


/**
 * Renders the head of the skin in [base64Texture] (a profile's textures property) at [scale]; the
 * default skin if it names none.
 *
 * @throws java.io.IOException if the skin cannot be downloaded
 */
public suspend fun renderHead(base64Texture: String, scale: Int = 1): List<Component> {
    val textureProperty = decodeTextureString(base64Texture)
    val skinUrl = textureProperty.textures.skin?.url ?: DEFAULT_SKIN_URL
    val skinImage = getImageFromUrl(URI.create(skinUrl).toURL())

    val firstLayer = getFirstHeadPixelsFromImage(skinImage)
    val secondLayer = getSecondHeadPixelsFromImage(skinImage)

    return getHeadRowsByLayers(listOf(firstLayer, secondLayer), scale)
}

/**
 * Renders the head of the player [uuid] at [scale], from their skin on Mojang's session server (the
 * default skin if they have none). Heads are cached for a while.
 *
 * @throws java.io.IOException if Mojang cannot be reached, answers with an error (unknown account,
 * rate limit) or does not answer in time
 */
public suspend fun getHeadRowsByUuid(uuid: UUID, scale: Int = 1): List<Component> {
    val (firstLayer, secondLayer) = headPixelCache.get(uuid)

    return getHeadRowsByLayers(listOf(firstLayer, secondLayer), scale)
}

private fun mergeHeadLayers(layers: List<HeadArray>): HeadArray {
    val merged = Array(HEAD_SIZE) { Array<TextColor?>(HEAD_SIZE) { null } }

    for (layer in layers) {
        for (y in 0 until HEAD_SIZE) {
            for (x in 0 until HEAD_SIZE) {
                val color = layer[x][y]

                if (color != null) {
                    merged[x][y] = color
                }
            }
        }
    }

    return merged
}

public fun getHeadRowsByLayers(
    layers: List<HeadArray>,
    scale: Int = 1
): List<Component> {
    val array = mergeHeadLayers(layers)
    val rows = mutableListOf<Component>()

    for (y in 0 until HEAD_SIZE) {
        val row = buildText {
            for (x in 0 until HEAD_SIZE) {
                val color = array[x][y]

                repeat(scale) {
                    text(calculateGlyphSpacing(-1))

                    if (color == null) {
                        text(calculateGlyphSpacing(9))
                    } else {
                        append(coloredPixel(color))
                    }
                }
            }
        }

        repeat(scale) {
            rows.add(row)
        }
    }

    return rows
}


private fun coloredPixel(color: TextColor, applyShadow: Boolean = true) = buildText {
    text(Pixels.PIXEL_9.char, color)

    if (applyShadow) {
        shadowColor(ShadowColor.none())
    }
}