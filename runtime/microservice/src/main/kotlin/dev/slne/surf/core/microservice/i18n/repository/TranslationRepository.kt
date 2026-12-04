package dev.slne.surf.core.microservice.i18n.repository

import dev.slne.surf.core.i18n.text.TextParser
import dev.slne.surf.core.microservice.i18n.table.TranslationsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.like
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.batchInsert
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.update
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.upsert
import java.time.OffsetDateTime
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.toList

object TranslationRepository {
    /**
     * What seeding changed.
     *
     * @property inserted texts of keys the table did not have
     * @property refreshed unedited texts whose default changed
     * @property changedKeys the keys inserted or refreshed, language to keys
     * @property drifted edited texts whose placeholders no longer match their default
     */
    data class SeedResult(
        val inserted: Int,
        val refreshed: Int,
        val changedKeys: Map<String, List<String>>,
        val drifted: List<SeedText> = emptyList(),
    )

    /** One text of one language. */
    data class SeedText(val language: String, val key: String, val text: String)

    /**
     * What seeding has to write.
     *
     * @property missing texts of keys the table does not have
     * @property changed unedited texts whose default differs
     * @property drifted edited texts (kept as they are) whose placeholders differ from their
     *   default's, so the edit shows a removed placeholder literally or misses a new one; the
     *   [SeedText.text] is the new default
     */
    data class SeedPlan(val missing: List<SeedText>, val changed: List<SeedText>, val drifted: List<SeedText> = emptyList())

    /** A stored text and whether somebody edited it. */
    data class StoredText(val text: String, val edited: Boolean)

    /**
     * The rules of seeding, for surf-core's defaults and plugin defaults alike: a key the table
     * lacks is inserted, an unedited text that differs from its default is refreshed, an edited
     * text is never touched.
     *
     * @param stored the stored texts by language and key
     * @param defaults the defaults, language to key to text
     */
    fun plan(stored: Map<Pair<String, String>, StoredText>, defaults: Map<String, Map<String, String>>): SeedPlan {
        val missing = mutableListOf<SeedText>()
        val changed = mutableListOf<SeedText>()
        val drifted = mutableListOf<SeedText>()

        for ((language, texts) in defaults) {
            for ((key, text) in texts) {
                val current = stored[language to key]
                when {
                    current == null -> missing += SeedText(language, key, text)
                    !current.edited && current.text != text -> changed += SeedText(language, key, text)
                    current.edited && current.text != text &&
                            TextParser.parse(current.text).placeholderNames != TextParser.parse(text).placeholderNames ->
                        drifted += SeedText(language, key, text)
                }
            }
        }
        return SeedPlan(missing, changed, drifted)
    }

    /** Every stored text, language to key to text. */
    suspend fun findAll(): Map<String, Map<String, String>> = suspendTransaction {
        val result = linkedMapOf<String, MutableMap<String, String>>()
        TranslationsTable.selectAll().collect {
            result.getOrPut(it[TranslationsTable.language]) { linkedMapOf() }[it[TranslationsTable.key]] =
                it[TranslationsTable.text]
        }
        result
    }

    /** The stored texts of [keys] in [language]; every key of [language] if [keys] is empty. */
    suspend fun find(language: String, keys: Collection<String>): Map<String, String> = suspendTransaction {
        val query = TranslationsTable.selectAll().where {
            if (keys.isEmpty()) {
                TranslationsTable.language eq language
            } else {
                (TranslationsTable.language eq language) and (TranslationsTable.key inList keys)
            }
        }
        query.toList().associate { it[TranslationsTable.key] to it[TranslationsTable.text] }
    }

    /**
     * Seeds [defaults] (language to key to text) by the rules of [plan]. With a [namespace] only
     * the stored texts of that namespace are read (a plugin's defaults). Must run inside a
     * transaction.
     */
    suspend fun seed(defaults: Map<String, Map<String, String>>, namespace: String? = null): SeedResult {
        val stored = hashMapOf<Pair<String, String>, StoredText>()
        val query = if (namespace == null) {
            TranslationsTable.selectAll()
        } else {
            // Namespaces are lowercase letters, digits and '-' (TranslationNamespaces), no LIKE wildcards.
            TranslationsTable.selectAll().where { TranslationsTable.key like "$namespace.%" }
        }
        query.collect {
            stored[it[TranslationsTable.language] to it[TranslationsTable.key]] =
                StoredText(it[TranslationsTable.text], it[TranslationsTable.edited])
        }

        val now = OffsetDateTime.now()
        val (missing, changed, drifted) = plan(stored, defaults)

        if (missing.isNotEmpty()) {
            TranslationsTable.batchInsert(missing, ignore = true, shouldReturnGeneratedValues = false) { (language, key, text) ->
                this[TranslationsTable.language] = language
                this[TranslationsTable.key] = key
                this[TranslationsTable.text] = text
                this[TranslationsTable.edited] = false
                this[TranslationsTable.updatedAt] = now
            }
        }

        for ((language, key, text) in changed) {
            TranslationsTable.update({
                (TranslationsTable.language eq language) and (TranslationsTable.key eq key) and
                        (TranslationsTable.edited eq false)
            }) {
                it[TranslationsTable.text] = text
                it[TranslationsTable.updatedAt] = now
            }
        }

        val changedKeys = (missing + changed).groupBy({ it.language }, { it.key })
        return SeedResult(missing.size, changed.size, changedKeys, drifted)
    }

    /** Whether any language has a text for [key] (a seeded default or an edit). */
    suspend fun exists(key: String): Boolean = suspendTransaction {
        TranslationsTable.selectAll().where { TranslationsTable.key eq key }.limit(1).count() > 0
    }

    /** Stores [text] as the edited text of [key] in [language]. */
    suspend fun set(language: String, key: String, text: String) = suspendTransaction {
        TranslationsTable.upsert(TranslationsTable.language, TranslationsTable.key) {
            it[this.language] = language
            it[this.key] = key
            it[this.text] = text
            it[edited] = true
            it[updatedAt] = OffsetDateTime.now()
        }

        Unit
    }

    /** How many texts are stored. */
    suspend fun count(): Int = suspendTransaction { TranslationsTable.selectAll().count().toInt() }
}
