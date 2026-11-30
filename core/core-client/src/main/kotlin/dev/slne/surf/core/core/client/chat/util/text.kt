package dev.slne.surf.core.core.client.chat.util

import dev.slne.surf.api.core.messages.adventure.*
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import java.net.URI
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextReplacementConfig

private val linkRegex = Regex("(?i)\\b((https?://)?[\\w-]+(\\.[\\w-]+)+(/\\S*)?)\\b")

/** [rawMessage] with every link clickable; the hover of the links is in [language]. */
fun updateLinks(rawMessage: Component, language: String): Component {
    var message = rawMessage
    val text = rawMessage.plain()
    val hover by lazy { SurfTranslations.translate(language, "chat.message.link-hover") }

    linkRegex.findAll(text).forEach { match ->
        runCatching {
            val url = if (match.value.startsWith("http://") || match.value.startsWith("https://")) {
                match.value
            } else {
                "https://${match.value}"
            }

            val uri = URI(url)
            uri.toURL()

            message = message.replaceText(
                TextReplacementConfig.builder()
                    .match(Regex.escape(match.value))
                    .replacement(
                        buildText {
                            text(match.value)
                            hoverEvent(hover)
                            clickOpensUrl(url)
                        }
                    )
                    .build()
            )
        }
    }

    return message
}
