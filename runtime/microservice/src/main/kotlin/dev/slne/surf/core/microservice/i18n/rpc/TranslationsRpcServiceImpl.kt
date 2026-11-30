package dev.slne.surf.core.microservice.i18n.rpc

import dev.slne.surf.core.core.common.change.ChangeTypes
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.i18n.rpc.TranslationSetResult
import dev.slne.surf.core.core.common.i18n.rpc.TranslationSetResult.Status
import dev.slne.surf.core.core.common.i18n.rpc.TranslationsRpcService
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.i18n.text.TextParser
import dev.slne.surf.core.microservice.i18n.repository.TranslationRepository

/**
 * Serves and edits the texts. [defaults] are the texts of the jar (language to key to text), the
 * list of keys that may be edited; every edit is announced as a `translation` change on [Changes].
 */
class TranslationsRpcServiceImpl(
    private val defaults: Map<String, Map<String, String>>,
) : TranslationsRpcService {

    override suspend fun findAllTranslations(): Map<String, Map<String, String>> = TranslationRepository.findAll()

    override suspend fun findTranslations(language: String, keys: List<String>): Map<String, String> =
        TranslationRepository.find(language, keys)

    override suspend fun setTranslation(language: String, key: String, text: String): TranslationSetResult {
        val lang = Languages.supported(language) ?: return TranslationSetResult(Status.UNKNOWN_LANGUAGE)
        if (defaults.values.none { key in it }) return TranslationSetResult(Status.UNKNOWN_KEY)

        val parsed = TextParser.parse(text)
        if (parsed.problems.isNotEmpty()) {
            return TranslationSetResult(
                Status.INVALID_TEXT,
                parsed.problems.map { "${it.type.name.lowercase()} at ${it.offset}: ${it.source}" }
            )
        }

        val warnings = placeholderWarnings(lang, key, parsed.placeholderNames)

        TranslationRepository.set(lang, key, text)
        Changes.publish(ChangeTypes.translation(lang, listOf(key)))

        return TranslationSetResult(if (warnings.isEmpty()) Status.STORED else Status.STORED_WITH_WARNINGS, warnings)
    }

    override suspend fun announceReload(): Int {
        for (language in Languages.SUPPORTED) Changes.publish(ChangeTypes.translation(language))
        return TranslationRepository.count()
    }

    /**
     * The placeholders of a new text of [key] in [language] that differ from the other languages'
     * text, compared with the stored German text (or, for German, the English one).
     */
    private suspend fun placeholderWarnings(language: String, key: String, names: Set<String>): List<String> {
        val reference = if (language == Languages.FALLBACK) Languages.EN else Languages.FALLBACK
        val referenceText = TranslationRepository.find(reference, listOf(key))[key]
            ?: defaults[reference]?.get(key)
            ?: return emptyList()
        val expected = TextParser.parse(referenceText).placeholderNames

        return buildList {
            (expected - names).sorted().forEach { add("missing {$it} (used in $reference)") }
            (names - expected).sorted().forEach { add("unknown {$it} (not used in $reference)") }
        }
    }
}
