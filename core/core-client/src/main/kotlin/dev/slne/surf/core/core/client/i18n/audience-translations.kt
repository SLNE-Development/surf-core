package dev.slne.surf.core.core.client.i18n

import dev.slne.surf.core.i18n.Languages
import kotlin.jvm.optionals.getOrNull
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.identity.Identity
import net.kyori.adventure.text.Component

/**
 * The language of this audience: for a player the one of [SurfTranslations.language] (setting,
 * then client), for anything else with a locale (a Minestom console, …) the language of that
 * locale, otherwise [Languages.FALLBACK] (consoles, command blocks).
 */
fun Audience.language(): String {
    get(Identity.UUID).getOrNull()?.let { return SurfTranslations.language(it) }
    get(Identity.LOCALE).getOrNull()?.let { return Languages.ofLocale(it) }
    return Languages.FALLBACK
}

/** [key] rendered in the [language] of this audience with [placeholders]. */
fun Audience.translate(key: String, vararg placeholders: Pair<String, Any?>): Component =
    SurfTranslations.translate(language(), key, *placeholders)

/** Sends [key] rendered in the [language] of this audience with [placeholders]. */
fun Audience.sendTranslated(key: String, vararg placeholders: Pair<String, Any?>) =
    sendMessage(translate(key, *placeholders))
