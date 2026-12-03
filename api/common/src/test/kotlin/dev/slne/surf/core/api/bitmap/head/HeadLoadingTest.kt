package dev.slne.surf.core.api.bitmap.head

import java.awt.image.BufferedImage
import java.io.IOException
import java.net.URL
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class HeadLoadingTest {

    private val uuid = UUID.randomUUID()
    private val requested = mutableListOf<String>()

    private suspend fun skin(url: URL): BufferedImage {
        requested += url.toString()
        return BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)
    }

    private fun textures(json: String): String = Base64.getEncoder().encodeToString(json.toByteArray())

    @Test
    fun `an account without textures gets the default skin`() {
        runBlocking { loadHead(uuid, { null }, ::skin) }

        assertEquals(listOf(DEFAULT_SKIN_URL), requested)
    }

    @Test
    fun `a profile without a skin gets the default skin`() {
        val noSkin = textures("""{"timestamp":0,"profileId":"x","profileName":"x","textures":{}}""")

        runBlocking { loadHead(uuid, { noSkin }, ::skin) }

        assertEquals(listOf(DEFAULT_SKIN_URL), requested)
    }

    @Test
    fun `a profile with a skin is drawn from it`() {
        val url = "https://textures.minecraft.net/texture/abc"
        val withSkin = textures(
            """{"timestamp":0,"profileId":"x","profileName":"x","textures":{"SKIN":{"url":"$url"}}}"""
        )

        runBlocking { loadHead(uuid, { withSkin }, ::skin) }

        assertEquals(listOf(url), requested)
    }

    @Test
    fun `a failing lookup is an ordinary exception, not an Error`() {
        assertThrows<IOException> {
            runBlocking { loadHead(uuid, { throw IOException("rate limited") }, ::skin) }
        }
    }
}
