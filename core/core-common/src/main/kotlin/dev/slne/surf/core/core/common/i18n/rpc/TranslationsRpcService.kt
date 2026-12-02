package dev.slne.surf.core.core.common.i18n.rpc

import dev.slne.surf.rabbitmq.api.rpc.RpcService
import kotlinx.serialization.Serializable

/**
 * The texts of every feature, stored by the microservice in the table `translations` (schema
 * `surf-core`). See `docs/translations.md`.
 */
@RpcService
interface TranslationsRpcService {
    /** Every stored text, language to key to text. */
    suspend fun findAllTranslations(): Map<String, Map<String, String>>

    /**
     * The stored texts of [keys] in [language], key to text; keys without a text are missing.
     * An empty [keys] means every key of [language].
     */
    suspend fun findTranslations(language: String, keys: List<String>): Map<String, String>

    /**
     * Stores [text] as the text of [key] in [language], marks it as edited (the defaults of the
     * jar never overwrite it again) and announces the change on the change bus, so every server
     * reloads it.
     */
    suspend fun setTranslation(language: String, key: String, text: String): TranslationSetResult

    /**
     * Seeds the defaults a plugin ships for [namespace] (language to key to text, see
     * `SurfTranslationsApi.registerTranslations`) by the rules of surf-core's own defaults:
     * missing keys are inserted, unedited texts that differ are refreshed, edited texts are never
     * touched. Every key that changed is announced on the change bus, so every server shows it.
     * Called by every server that registers the namespace, on each start; the microservice cannot
     * read plugin jars itself.
     */
    suspend fun seedDefaults(namespace: String, texts: Map<String, Map<String, String>>): TranslationSeedResult

    /**
     * Announces every language as changed, so every server loads all texts again (after texts
     * were edited in the database directly). Returns the number of stored texts.
     */
    suspend fun announceReload(): Int
}

/**
 * The answer to [TranslationsRpcService.setTranslation].
 *
 * @property status whether the text was stored
 * @property problems what is malformed in the text ([Status.INVALID_TEXT]) or which placeholders
 *           differ from the German text ([Status.STORED_WITH_WARNINGS])
 */
@Serializable
data class TranslationSetResult(val status: Status, val problems: List<String> = emptyList()) {
    @Serializable
    enum class Status {
        /** Stored. */
        STORED,

        /** Stored, but its placeholders differ from the German text, see [problems]. */
        STORED_WITH_WARNINGS,

        /** Not stored: the language is not supported. */
        UNKNOWN_LANGUAGE,

        /** Not stored: neither surf-core nor a registered plugin namespace has this key. */
        UNKNOWN_KEY,

        /** Not stored: the text is malformed, see [problems]. */
        INVALID_TEXT,
    }
}

/**
 * The answer to [TranslationsRpcService.seedDefaults].
 *
 * @property status whether the texts were seeded
 * @property inserted texts of keys the table did not have
 * @property refreshed unedited texts whose default changed
 * @property problems why the texts were refused ([Status.REJECTED]), or the languages that were
 *           skipped because they are not supported
 */
@Serializable
data class TranslationSeedResult(
    val status: Status,
    val inserted: Int = 0,
    val refreshed: Int = 0,
    val problems: List<String> = emptyList(),
) {
    @Serializable
    enum class Status {
        /** Seeded (possibly nothing changed). */
        SEEDED,

        /** Nothing seeded: an invalid or surf-core namespace, or keys outside it, see [problems]. */
        REJECTED,
    }
}
