package dev.slne.surf.core.core.client.chat.util

import dev.slne.surf.api.core.messages.adventure.*
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextReplacementConfig

/**
 * [rawMessage] with every link clickable; the hover of the links is in [language].
 *
 * Links are found by [ChatLinks], the detection the link filter uses too, in a single pass. Links
 * that are not opened in a browser (IP addresses, other schemes) stay plain text.
 */
fun updateLinks(rawMessage: Component, language: String): Component {
    val hover by lazy { SurfTranslations.translate(language, "chat.message.link-hover") }

    return rawMessage.replaceText(
        TextReplacementConfig.builder()
            .match(ChatLinks.regex.toPattern())
            .replacement { result, builder ->
                val link = ChatLinks.parse(result.group())
                val url = link.url ?: return@replacement builder

                buildText {
                    text(link.text)
                    hoverEvent(hover)
                    clickOpensUrl(url)
                }
            }
            .build()
    )
}
