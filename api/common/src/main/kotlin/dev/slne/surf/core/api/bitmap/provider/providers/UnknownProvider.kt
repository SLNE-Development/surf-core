package dev.slne.surf.core.api.bitmap.provider.providers

import dev.slne.surf.core.api.bitmap.provider.BitmapProvider
import dev.slne.surf.core.api.bitmap.provider.CharProvider
import dev.slne.surf.core.api.bitmap.provider.Provider

/**
 * UnknownProvider is a singleton implementation of the [Provider] interface that provides
 * a default [CharProvider] instance for any given input character. This implementation
 * always maps the input character to a [CharProvider] object having the same character
 * and a default width of 0.
 *
 * [BitmapProvider] no longer uses it as its fallback: a character passed through with width 0 is
 * still drawn with the default font's advance, which shifts the text against its background.
 * Characters without a glyph are left out instead.
 *
 * @constructor This is a singleton object and does not require explicit instantiation.
 */
public data object UnknownProvider : Provider {
    override fun findChar(input: Char): CharProvider = CharProvider(
        input, 0
    )
}