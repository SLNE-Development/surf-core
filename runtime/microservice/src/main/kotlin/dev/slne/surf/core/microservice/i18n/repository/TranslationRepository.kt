package dev.slne.surf.core.microservice.i18n.repository

import dev.slne.surf.core.microservice.i18n.table.TranslationsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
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
     */
    data class SeedResult(val inserted: Int, val refreshed: Int)

    private data class StoredText(val text: String, val edited: Boolean)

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
     * Inserts every text of [defaults] (language to key to text) whose key is missing and replaces
     * unedited texts that differ from their default. Edited texts are never touched. Must run
     * inside a transaction.
     */
    suspend fun seed(defaults: Map<String, Map<String, String>>): SeedResult {
        val stored = hashMapOf<Pair<String, String>, StoredText>()
        TranslationsTable.selectAll().collect {
            stored[it[TranslationsTable.language] to it[TranslationsTable.key]] =
                StoredText(it[TranslationsTable.text], it[TranslationsTable.edited])
        }

        val now = OffsetDateTime.now()
        val missing = mutableListOf<Triple<String, String, String>>()
        val changed = mutableListOf<Triple<String, String, String>>()

        for ((language, texts) in defaults) {
            for ((key, text) in texts) {
                val current = stored[language to key]
                when {
                    current == null -> missing += Triple(language, key, text)
                    !current.edited && current.text != text -> changed += Triple(language, key, text)
                }
            }
        }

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

        return SeedResult(missing.size, changed.size)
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
