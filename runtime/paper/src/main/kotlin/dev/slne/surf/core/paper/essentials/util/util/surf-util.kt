package dev.slne.surf.core.paper.essentials.util.util

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import java.time.Duration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ComponentLike
import net.kyori.adventure.text.format.Style

fun SurfComponentBuilder.translatable(key: String, vararg args: ComponentLike) =
    append(Component.translatable(key, Style.empty(), *args))

/**
 * This duration in [language] with every non-zero part down to seconds ("1 Minute, 5 Sekunden"),
 * in the variable value colour; a negative duration reads as unlimited.
 */
fun Duration.countdown(language: String): Component {
    if (isNegative) {
        return SurfTranslations.translate(language, "essentials.duration.unlimited").color(Colors.VARIABLE_VALUE)
    }

    var millis = toMillis()

    val days = millis / 86_400_000
    millis %= 86_400_000

    val hours = millis / 3_600_000
    millis %= 3_600_000

    val minutes = millis / 60_000
    millis %= 60_000

    val seconds = millis / 1000
    millis %= 1000

    val parts = listOf(
        "common.time.days" to days,
        "common.time.hours" to hours,
        "common.time.minutes" to minutes,
        "essentials.duration.seconds" to seconds,
    ).filter { (_, value) -> value > 0 }.ifEmpty {
        if (millis > 0) listOf("essentials.duration.milliseconds" to millis) else emptyList()
    }

    return parts.joinToComponent { (key, value) ->
        SurfTranslations.translate(language, key, "count" to value).color(Colors.VARIABLE_VALUE)
    }
}

fun SurfComponentBuilder.coloredDuration(
    duration: Duration,
    good: Duration = Duration.ofMillis(200),
    okay: Duration = Duration.ofMillis(1000)
) {
    val millis = duration.toMillis()
    when {
        duration < good -> text(
            millis.toString() + "ms",
            Colors.GREEN
        )

        duration < okay -> text(
            millis.toString() + "ms",
            Colors.YELLOW
        )

        else -> text(millis.toString() + "ms", Colors.RED)
    }
}

fun SurfComponentBuilder.coloredPing(
    ping: Long
) = coloredDuration(Duration.ofMillis(ping), Duration.ofMillis(100), Duration.ofMillis(300))
