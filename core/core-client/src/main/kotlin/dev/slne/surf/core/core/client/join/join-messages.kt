package dev.slne.surf.core.core.client.join

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import net.kyori.adventure.text.Component

private val log = logger()

/** Footer of disconnect messages: "Bitte versuche es später erneut." (surf-api's `RETRY_LATER_FOOTER`). */
const val RETRY_LATER_KEY = "join.disconnect.retry-later"

/**
 * A [JoinAttempt] that already knows the language of the joining player, e.g. because the proxy,
 * where the player is connected, sent it along with its join check ([BackendJoinChecks]).
 */
interface LocalizedJoinAttempt : JoinAttempt {
    /** The language to refuse the player in, `null` if unknown. */
    val language: String?
}

/**
 * The language a refusal of this attempt is written in: the one the attempt carries
 * ([LocalizedJoinAttempt]), otherwise [SurfTranslations.language] (setting, then client). A player
 * who is not connected to this server yet (Paper's pre-login, the proxy's login) has neither, so they
 * get [Languages.FALLBACK].
 */
fun JoinAttempt.language(): String {
    (this as? LocalizedJoinAttempt)?.language?.let { return it }
    return try {
        SurfTranslations.language(uuid)
    } catch (e: Exception) {
        log.atWarning().log("Could not resolve the language of %s for a join check: %s", name, e.toString())
        Languages.FALLBACK
    }
}

/**
 * The answer of `/surfcore join requirements` (`/surfcorevelocity join requirements` with [proxy]):
 * the registered requirement [ids] in check order, in [language].
 */
fun joinRequirementsMessage(language: String, ids: List<String>, proxy: Boolean): Component {
    val prefix = if (proxy) "join.requirements.proxy-" else "join.requirements."
    if (ids.isEmpty()) {
        return SurfTranslations.translate(language, "${prefix}none")
    }

    val list = ids.joinToComponent { SurfTranslations.translate(language, "join.requirements.entry", "id" to it) }
    return SurfTranslations.translate(language, "${prefix}list", "requirements" to list)
}

/**
 * A disconnect message in surf-api's layout (`appendDisconnectMessage`: header, [titleKey] in
 * capitals, [reasonKey], [footerKey]) with the texts in [language]. [titleKey] is a plain text;
 * [placeholders] apply to the reason and the footer.
 */
fun translatedDisconnectMessage(
    language: String,
    titleKey: String,
    reasonKey: String,
    footerKey: String = RETRY_LATER_KEY,
    vararg placeholders: Pair<String, Any?>,
): Component = buildText {
    appendDisconnectMessage(SurfTranslations.translator.raw(titleKey, language), {
        append(SurfTranslations.translate(language, reasonKey, *placeholders))
    }, {
        append(SurfTranslations.translate(language, footerKey, *placeholders))
    })
}
