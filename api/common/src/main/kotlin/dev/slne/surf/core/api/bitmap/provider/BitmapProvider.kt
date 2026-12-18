package dev.slne.surf.core.api.bitmap.provider

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.bitmap.provider.providers.AlphabetProvider
import dev.slne.surf.core.api.bitmap.provider.providers.NumberProvider
import dev.slne.surf.core.api.bitmap.provider.providers.UtilityProvider
import dev.slne.surf.core.api.bitmap.utils.BITMAP_BACKGROUND
import dev.slne.surf.core.api.bitmap.utils.Spacing
import dev.slne.surf.core.api.bitmap.utils.calculateGlyphSpacing
import java.util.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import net.kyori.adventure.text.format.TextColor

/**
 * Provides functionalities for mapping input strings into visual representations of characters using character
 * providers. It supports translating input text to graphical components or serialized string representations
 * with customizable foreground and background colors.
 */
public object BitmapProvider {

    // No fallback: a character without a glyph has no known width, and the background would no longer line up
    // with the text behind it, so such characters are left out (see translateToComponent).
    private val providers = LinkedList<Provider>().apply {
        add(AlphabetProvider)
        add(NumberProvider)
        add(UtilityProvider)
    }

    /**
     * Translates the input string into a text component representation, where each character
     * is mapped to a styled component with the specified foreground and background colors.
     *
     * The input is lower-cased. Characters without a bitmap glyph (letters outside a to z such as umlauts,
     * and symbols the providers do not know, such as `@`) are left out, since their width is unknown and
     * the text would drift away from its background. Spaces are four pixels wide.
     *
     * @param input The string to be translated into a text component.
     * @param foregroundColor The foreground color to apply to the characters in the text component.
     * @param backgroundColor The background color to apply behind the characters in the text component.
     * @param shadowColor The shadow color to apply to the characters in the text component.
     * @param affixAmount The number of affix characters to add on each side of the text component for padding.
     *
     * @return A text component representing the input string with the specified styling.
     */
    public fun translateToComponent(
        input: String,
        foregroundColor: TextColor,
        backgroundColor: TextColor,
        shadowColor: ShadowColor = ShadowColor.none(),
        affixAmount: Int = 2
    ): Component {
        val input = input.lowercase()
        val translated = translateToCharProviders(input)
        val background = translated.map { it.generateBackground() }
        val glyphs = translated.map { it.char }

        val backgroundString = background.joinToString(Spacing.NEGATIVE_SPACE_ONE.char.toString())
            .dropLast(2)

        return buildText {
            append {
                // Prefix
                repeat(affixAmount) {
                    text(BITMAP_BACKGROUND)
                    text(Spacing.NEGATIVE_SPACE_ONE.char)
                }

                text(backgroundString)

                // Suffix
                repeat(affixAmount) {
                    text(Spacing.NEGATIVE_SPACE_ONE.char)
                    text(BITMAP_BACKGROUND)
                }

                color(backgroundColor)
            }

            append {
                text(calculateGlyphSpacing(-translated.sumOf { it.width } - affixAmount))
                text(glyphs.joinToString(""))

                color(foregroundColor)
                shadowColor(shadowColor)
            }

            text(calculateGlyphSpacing(affixAmount))
        }
    }

    private fun translateOneChar(char: Char) =
        providers.firstNotNullOfOrNull { it.findChar(char) }

    private fun translateToCharProviders(input: String): LinkedList<CharProvider> {
        val list = LinkedList<CharProvider>()

        for (char in input) {
            val provider = translateOneChar(char)

            if (provider != null) {
                list.add(provider)
            }
        }

        return list
    }

}