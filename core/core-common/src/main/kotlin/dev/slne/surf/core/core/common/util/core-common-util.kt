package dev.slne.surf.core.core.common.util

import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration

/** [text] in the red of error codes on disconnect screens. */
fun SurfComponentBuilder.niceRed(text: String, vararg decoration: TextDecoration) = text(
    text,
    TextColor.color(227, 0, 58), *decoration
)
