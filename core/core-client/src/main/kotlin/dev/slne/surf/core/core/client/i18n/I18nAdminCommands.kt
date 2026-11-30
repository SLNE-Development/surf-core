package dev.slne.surf.core.core.client.i18n

import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.common.i18n.rpc.TranslationSetResult.Status
import dev.slne.surf.core.i18n.Languages
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * The admin actions of `/surfcore i18n` (`/surfcorevelocity i18n`) every platform runs. Every
 * answer is rendered in [language], the language of the sender.
 */
object I18nAdminCommands {
    const val RELOAD_DESCRIPTION = "i18n.admin.help.reload"
    const val SET_DESCRIPTION = "i18n.admin.help.set"
    const val SET_ARGUMENTS = "<language> <key> <text>"

    /** How many keys the key argument suggests at most. */
    private const val MAX_SUGGESTIONS = 100

    /**
     * Tells every server to load all texts again (after edits in the database) and reloads them
     * here at once.
     */
    suspend fun reload(language: String): CommandOutcome = coroutineScope {
        val announced = async { SurfTranslations.rpcService.announceReload() }
        val loaded = SurfTranslations.reloadAll()
        announced.await()

        reply(SurfTranslations.translate(language, "i18n.admin.reloaded", "count" to loaded))
    }

    /**
     * Stores [text] as the text of [key] in [targetLanguage]; the microservice announces it, so it
     * applies on every server within moments.
     */
    suspend fun set(language: String, targetLanguage: String, key: String, text: String): CommandOutcome {
        val result = SurfTranslations.rpcService.setTranslation(targetLanguage, key, text)

        return when (result.status) {
            Status.STORED -> reply(stored(language, targetLanguage, key))
            Status.STORED_WITH_WARNINGS -> reply(
                stored(language, targetLanguage, key)
                    .appendNewline()
                    .append(
                        SurfTranslations.translate(
                            language, "i18n.admin.set.placeholder-warning",
                            "problems" to result.problems.joinToString(", ")
                        )
                    )
            )

            Status.UNKNOWN_LANGUAGE -> failure(
                SurfTranslations.translate(
                    language, "i18n.admin.set.unknown-language",
                    "language" to targetLanguage, "languages" to Languages.SUPPORTED.joinToString(", ")
                )
            )

            Status.UNKNOWN_KEY -> failure(SurfTranslations.translate(language, "i18n.admin.set.unknown-key", "key" to key))
            Status.INVALID_TEXT -> failure(
                SurfTranslations.translate(language, "i18n.admin.set.invalid-text", "problems" to result.problems.joinToString(", "))
            )
        }
    }

    private fun stored(language: String, targetLanguage: String, key: String) =
        SurfTranslations.translate(language, "i18n.admin.set.stored", "key" to key, "language" to targetLanguage)

    /** The keys starting with [input] (ignoring case), for the key argument. */
    fun keySuggestions(input: String): List<String> = SurfTranslations.bundle.keys(Languages.FALLBACK)
        .filter { it.startsWith(input, ignoreCase = true) }
        .sorted()
        .take(MAX_SUGGESTIONS)

    /** The languages, for the language argument. */
    val languageSuggestions: List<String> get() = Languages.SUPPORTED
}
