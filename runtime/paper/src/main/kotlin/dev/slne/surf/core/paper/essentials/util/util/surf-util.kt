package dev.slne.surf.core.paper.essentials.util.util

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import java.time.Duration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ComponentLike
import net.kyori.adventure.text.format.Style

fun SurfComponentBuilder.translatable(key: String, vararg args: ComponentLike) =
    append(Component.translatable(key, Style.empty(), *args))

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
