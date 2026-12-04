package dev.slne.surf.core.api.bitmap.provider

import dev.slne.surf.core.api.bitmap.provider.providers.AlphabetProvider
import dev.slne.surf.core.api.bitmap.provider.providers.UtilityProvider
import dev.slne.surf.core.api.bitmap.utils.BITMAP_BACKGROUND
import dev.slne.surf.core.api.bitmap.utils.Spacing
import dev.slne.surf.core.api.bitmap.utils.calculateGlyphSpacing
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.NamedTextColor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BitmapProviderTest {

    private fun translate(input: String, affix: Int = 2) =
        plain(BitmapProvider.translateToComponent(input, NamedTextColor.WHITE, NamedTextColor.BLACK, affixAmount = affix))

    private fun plain(component: Component): String = buildString {
        if (component is TextComponent) append(component.content())
        component.children().forEach { append(plain(it)) }
    }

    private val a = AlphabetProvider.findChar('a')!!
    private val b = AlphabetProvider.findChar('b')!!

    @Test
    fun `a space is a glyph of known width`() {
        assertEquals(UtilityProvider.space, UtilityProvider.findChar(' '))
        assertEquals(Spacing.POSITIVE_SPACE_FOUR.spacing, UtilityProvider.space.width)
    }

    @Test
    fun `the text is moved back by exactly the width its background covers`() {
        val text = translate("a b", affix = 2)
        val widths = a.width + UtilityProvider.space.width + b.width

        assertTrue(
            text.contains(calculateGlyphSpacing(-widths - 2) + "${a.char}${UtilityProvider.space.char}${b.char}"),
            "the shift back has to include the four pixels of the space"
        )
    }

    @Test
    fun `the background is as wide as the glyphs in front of it`() {
        fun backgroundColumns(input: String) = translate(input, affix = 0).count { it == BITMAP_BACKGROUND }

        // Every glyph adds its width in background columns, a space included.
        assertEquals(backgroundColumns("ab") + UtilityProvider.space.width, backgroundColumns("a b"))
    }

    @Test
    fun `no empty background sits between two separators`() {
        val negative = Spacing.NEGATIVE_SPACE_ONE.char

        assertFalse(translate("a b c").contains("$negative$negative"))
    }

    @Test
    fun `characters without a glyph are left out`() {
        assertEquals(translate("ab"), translate("aäb"))
        assertEquals(translate("ab"), translate("a@b"))
    }

    @Test
    fun `empty input renders only the padding`() {
        val text = translate("", affix = 2)

        assertEquals(4, text.count { it == BITMAP_BACKGROUND })
    }
}
