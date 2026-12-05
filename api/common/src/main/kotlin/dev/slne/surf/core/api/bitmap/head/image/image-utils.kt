package dev.slne.surf.core.api.bitmap.head.image

import dev.slne.surf.core.api.bitmap.head.*
import dev.slne.surf.core.api.bitmap.head.texture.HTTP_TIMEOUT_MILLIS
import java.awt.Color
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.IOException
import java.net.URL
import javax.imageio.ImageIO
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.kyori.adventure.text.format.TextColor

public fun getFirstHeadPixelsFromImage(image: Image): HeadArray =
    getPixelsFromImage(image, HEAD_OFFSET_X, HEAD_OFFSET_Y)

public fun getSecondHeadPixelsFromImage(image: Image): HeadArray =
    getPixelsFromImage(image, SECOND_HEAD_OFFSET_X, SECOND_HEAD_OFFSET_Y)

private fun getPixelsFromImage(image: Image, offsetX: Int, offsetY: Int): HeadArray {
    val bufferedImage = convertImageToBufferedImage(image)
    val rows = Array(8) { Array<TextColor?>(8) { null } }

    for (y in 0 until HEAD_SIZE) {
        for (x in 0 until HEAD_SIZE) {
            val rgb = bufferedImage.getRGB(offsetX + x, offsetY + y)
            val color = Color(rgb, true)

            rows[x][y] = if (color.alpha == 0) {
                null
            } else {
                TextColor.color(color.red, color.green, color.blue)
            }
        }
    }

    return rows
}

public fun convertImageToBufferedImage(image: Image): BufferedImage {
    return if (image is BufferedImage) {
        image
    } else {
        val bufferedImage =
            BufferedImage(image.getWidth(null), image.getHeight(null), BufferedImage.TYPE_INT_ARGB)
        val graphics = bufferedImage.createGraphics()

        graphics.drawImage(image, 0, 0, null)
        graphics.dispose()

        bufferedImage
    }
}

/**
 * Downloads the image at [url] on [Dispatchers.IO].
 *
 * @throws IOException if it cannot be downloaded within the timeouts or is no image
 */
public suspend fun getImageFromUrl(url: URL): Image = withContext(Dispatchers.IO) {
    val connection = url.openConnection()

    connection.connectTimeout = HTTP_TIMEOUT_MILLIS
    connection.readTimeout = HTTP_TIMEOUT_MILLIS
    connection.addRequestProperty("User-Agent", "Mozilla/5.0")
    connection.connect()

    connection.getInputStream().use {
        ImageIO.read(it) ?: throw IOException("$url is not an image")
    }
}