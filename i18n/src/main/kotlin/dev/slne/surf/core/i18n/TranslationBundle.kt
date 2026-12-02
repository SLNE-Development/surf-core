package dev.slne.surf.core.i18n

import dev.slne.surf.core.i18n.text.ParsedText
import dev.slne.surf.core.i18n.text.TextParser
import java.util.concurrent.ConcurrentHashMap

/**
 * An in-memory store of translation texts by language and key.
 *
 * Texts are parsed when they are stored, so lookups return ready-to-render trees. Reads never
 * block. Writes are serialised; a bulk replace becomes visible to readers at once, and a
 * single-key change made after it applies to the replaced contents.
 *
 * Language codes and keys are compared exactly, without case or format normalisation.
 */
class TranslationBundle {

    /** Serialises every write. */
    private val writeLock = Any()

    /** The current texts, language to key to entry. */
    @Volatile
    private var store: ConcurrentHashMap<String, ConcurrentHashMap<String, Entry>> = ConcurrentHashMap()

    /**
     * A stored text with its parsed form.
     *
     * @property text the text as stored
     * @property parsed the parsed form of [text]
     */
    private class Entry(val text: String, val parsed: ParsedText)

    /**
     * Returns the parsed text of a key in a language.
     *
     * @param language the language code
     * @param key the translation key
     * @return the parsed text, or `null` if the language has no text for the key
     */
    fun parsed(language: String, key: String): ParsedText? = store[language]?.get(key)?.parsed

    /**
     * Returns the text of a key in a language as stored.
     *
     * @param language the language code
     * @param key the translation key
     * @return the text, or `null` if the language has no text for the key
     */
    fun text(language: String, key: String): String? = store[language]?.get(key)?.text

    /**
     * Returns the languages that have at least one text.
     *
     * @return a snapshot of the language codes
     */
    fun languages(): Set<String> = store.filterValues { it.isNotEmpty() }.keys.toSet()

    /**
     * Returns the keys a language has texts for.
     *
     * @param language the language code
     * @return a snapshot of the keys; empty if the language is unknown
     */
    fun keys(language: String): Set<String> = store[language]?.keys?.toSet().orEmpty()

    /**
     * Stores or overwrites the text of one key in one language.
     *
     * @param language the language code
     * @param key the translation key
     * @param text the text in the translation text format
     */
    fun set(language: String, key: String, text: String) {
        val entry = Entry(text, TextParser.parse(text))
        synchronized(writeLock) {
            store.computeIfAbsent(language) { ConcurrentHashMap() }[key] = entry
        }
    }

    /**
     * Removes the text of one key in one language.
     *
     * @param language the language code
     * @param key the translation key
     * @return `true` if a text was removed
     */
    fun remove(language: String, key: String): Boolean = synchronized(writeLock) {
        val texts = store[language] ?: return false
        val removed = texts.remove(key) != null
        if (texts.isEmpty()) store.remove(language)
        removed
    }

    /**
     * Replaces every text of every language.
     *
     * Languages and keys missing from [texts] are removed.
     *
     * @param texts the new texts, language to key to text
     */
    fun replaceAll(texts: Map<String, Map<String, String>>) {
        val replacement = ConcurrentHashMap<String, ConcurrentHashMap<String, Entry>>()
        for ((language, keys) in texts) {
            if (keys.isNotEmpty()) replacement[language] = parse(keys)
        }
        synchronized(writeLock) {
            store = replacement
        }
    }

    /**
     * Replaces every text of one language and leaves the other languages unchanged.
     *
     * Keys missing from [texts] are removed from that language.
     *
     * @param language the language code
     * @param texts the new texts, key to text
     */
    fun replaceLanguage(language: String, texts: Map<String, String>) {
        val replacement = parse(texts)
        synchronized(writeLock) {
            if (replacement.isEmpty()) store.remove(language) else store[language] = replacement
        }
    }

    /**
     * Parses the texts of one language.
     *
     * @param texts key to text
     * @return key to entry
     */
    private fun parse(texts: Map<String, String>): ConcurrentHashMap<String, Entry> {
        val entries = ConcurrentHashMap<String, Entry>(texts.size)
        for ((key, text) in texts) entries[key] = Entry(text, TextParser.parse(text))
        return entries
    }
}
