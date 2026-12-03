package dev.slne.surf.core.api.bitmap.provider

import dev.slne.surf.core.api.bitmap.provider.providers.AlphabetProvider
import dev.slne.surf.core.api.bitmap.provider.providers.UtilityProvider
import dev.slne.surf.core.api.bitmap.utils.BITMAP_BACKGROUND
import dev.slne.surf.core.api.bitmap.utils.Pixels
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Checks the glyph tables of the providers against `bitmap/bitmaps.yml`, the font definition the resource pack is
 * built from (kept as a test resource, next to the textures it names).
 */
class GlyphTableTest {

    /** The single-character entries of `bitmaps.yml`: entry name without `bitmap_` to its character. */
    private val entries: Map<String, Char> by lazy {
        val yaml = checkNotNull(javaClass.getResource("/bitmap/bitmaps.yml")) { "bitmaps.yml is missing" }
            .readText()
        val result = LinkedHashMap<String, Char>()
        var name: String? = null

        for (line in yaml.lines()) {
            when {
                line.startsWith("bitmap_") && line.trimEnd().endsWith(":") ->
                    name = line.trimEnd().removeSuffix(":").removePrefix("bitmap_")

                line.trimStart().startsWith("char:") -> {
                    val value = line.substringAfter("char:").trim()
                    if (value.length == 1) result[name!!] = value.single()
                }
            }
        }

        result
    }

    /** The rows of the grid entry `bitmap_bitmap`, the letters and digits among others. */
    private val grid: String by lazy {
        val yaml = javaClass.getResource("/bitmap/bitmaps.yml")!!.readText().lines().joinToString("\n") { it.trimEnd() }
        yaml.substringAfter("bitmap_bitmap:").substringBefore("\n\n")
            .lines()
            .map { it.trim() }
            .filter { it.startsWith("- ") }
            .joinToString("") { it.removePrefix("- ") }
    }

    private fun camelCase(name: String) =
        name.split('_').mapIndexed { i, part -> if (i == 0) part else part.replaceFirstChar(Char::uppercase) }
            .joinToString("")

    @Test
    fun `every punctuation glyph uses the character bitmaps yml gives its texture`() {
        val special = mapOf("background" to BITMAP_BACKGROUND, "pixel_9" to Pixels.PIXEL_9.char)
        var compared = 0

        for ((name, char) in entries) {
            val expected = special[name] ?: run {
                val getter = "get" + camelCase(name).replaceFirstChar(Char::uppercase)
                val provider = UtilityProvider::class.java.getMethod(getter).invoke(UtilityProvider) as CharProvider
                provider.char
            }

            assertEquals(char, expected, "bitmap_$name")
            compared++
        }

        assertTrue(compared >= 28, "only $compared entries were compared")
    }

    @Test
    fun `curly brackets open and close the right way`() {
        assertEquals(entries.getValue("curly_bracket_open"), UtilityProvider.findChar('{')?.char)
        assertEquals(entries.getValue("curly_bracket_close"), UtilityProvider.findChar('}')?.char)
    }

    @Test
    fun `the letters are the first cells of the grid`() {
        for ((i, letter) in ('a'..'z').withIndex()) {
            assertEquals(grid[i], AlphabetProvider.findChar(letter)?.char, "'$letter'")
        }
    }
}
