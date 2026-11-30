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

        /** Not stored: no feature ships this key. */
        UNKNOWN_KEY,

        /** Not stored: the text is malformed, see [problems]. */
        INVALID_TEXT,
    }
}
