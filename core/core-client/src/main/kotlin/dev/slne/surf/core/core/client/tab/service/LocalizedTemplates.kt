package dev.slne.surf.core.core.client.tab.service

import dev.slne.surf.core.api.tab.placeholder.TabPlaceholder
import dev.slne.surf.core.i18n.Languages

/**
 * What rendering some templates depends on.
 */
interface TemplateDependencies {

    /**
     * Every known placeholder the templates name.
     */
    val placeholders: Set<TabPlaceholder>

    /**
     * Whether any of the templates has to be rendered for every player separately.
     */
    val rendersPerPlayer: Boolean

    /**
     * Whether any of the templates names [placeholder].
     */
    fun uses(placeholder: TabPlaceholder): Boolean = placeholder in placeholders

    /**
     * Whether any of the templates names the date or the time, and therefore has to be rendered
     * again when the clock moves on.
     */
    val usesClock: Boolean
        get() = uses(BuiltinPlaceholder.DATE) || uses(BuiltinPlaceholder.TIME)

    /**
     * Whether an update for [reason] can change what any of the templates renders as.
     */
    fun affectedBy(reason: TablistUpdateReason): Boolean = when (reason) {
        is TablistUpdateReason.Placeholders -> reason.placeholders.any { uses(it) }
        TablistUpdateReason.UnknownPlaceholders -> rendersPerPlayer
        TablistUpdateReason.Configuration -> true
    }
}

/**
 * The header and footer of every language, updated together.
 *
 * @param byLanguage the templates by language code; contains at least [Languages.FALLBACK]
 */
class LocalizedTemplates(private val byLanguage: Map<String, TablistTemplates>) : TemplateDependencies {

    init {
        require(Languages.FALLBACK in byLanguage) { "No templates for the language ${Languages.FALLBACK}" }
    }

    /**
     * The templates shown to players with [language].
     */
    fun of(language: String): TablistTemplates =
        byLanguage[language] ?: byLanguage.getValue(Languages.FALLBACK)

    override val placeholders: Set<TabPlaceholder> =
        byLanguage.values.flatMapTo(LinkedHashSet()) { it.placeholders }

    override val rendersPerPlayer: Boolean = byLanguage.values.any { it.rendersPerPlayer }
}
