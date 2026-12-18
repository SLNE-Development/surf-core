package dev.slne.surf.core.core.client.essentials.logic

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import java.time.Duration
import net.kyori.adventure.text.Component

/**
 * This duration in [language] with every non-zero part down to seconds ("1 Minute, 5 Sekunden"),
 * in the variable value colour; a negative duration ([INFINITE_DURATION]) reads as unlimited.
 */
fun Duration.countdown(language: String): Component {
    val parts = countdownParts()
        ?: return SurfTranslations.translate(language, "essentials.duration.unlimited").color(Colors.VARIABLE_VALUE)
    return parts.joinToComponent { (key, value) ->
        SurfTranslations.translate(language, key, "count" to value).color(Colors.VARIABLE_VALUE)
    }
}
