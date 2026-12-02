package dev.slne.surf.core.microservice.config.repository

import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.microservice.config.table.ConfigEntriesTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ResultRow
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.and
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.eq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.deleteWhere
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.insertIgnore
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.selectAll
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.update
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.upsert
import java.time.Instant
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList

object ConfigEntryRepository {
    private val t = ConfigEntriesTable

    suspend fun entriesInScopes(scopes: Collection<String>): List<ConfigEntry> = suspendTransaction {
        t.selectAll().where(t.scope inList scopes).map(::toEntry).toList()
    }

    suspend fun entriesOf(feature: String): List<ConfigEntry> = suspendTransaction {
        t.selectAll().where(t.feature eq feature).map(::toEntry).toList()
    }

    /**
     * Inserts the [defaults] whose key has no global entry yet and refreshes global entries that
     * are still untouched defaults (author [ConfigEntry.DEFAULT_AUTHOR]) but differ from [defaults];
     * entries someone edited are never changed. Returns the inserted or refreshed keys.
     */
    suspend fun seed(feature: String, globalScope: String, defaults: Map<String, String>): List<String> =
        suspendTransaction {
            val existing = t.selectAll()
                .where((t.feature eq feature) and (t.scope eq globalScope) and (t.key inList defaults.keys))
                .map { it[t.key] to toEntry(it) }
                .toList()
                .toMap()
            val now = Instant.now()
            val changed = mutableListOf<String>()
            for ((key, value) in defaults) {
                val entry = existing[key]
                if (entry == null) {
                    // insertIgnore: two servers starting at once may seed the same key.
                    val inserted = t.insertIgnore {
                        it[t.feature] = feature
                        it[t.scope] = globalScope
                        it[t.key] = key
                        it[t.value] = value
                        it[t.updatedAt] = now
                        it[t.updatedBy] = ConfigEntry.DEFAULT_AUTHOR
                    }.insertedCount > 0
                    if (inserted) changed += key
                } else if (entry.updatedBy == ConfigEntry.DEFAULT_AUTHOR && entry.value != value) {
                    t.update({
                        (t.feature eq feature) and (t.scope eq globalScope) and (t.key eq key) and
                            (t.updatedBy eq ConfigEntry.DEFAULT_AUTHOR)
                    }) {
                        it[t.value] = value
                        it[t.updatedAt] = now
                    }
                    changed += key
                }
            }
            changed
        }

    suspend fun setAll(feature: String, scope: String, values: Map<String, String>, author: String): List<ConfigEntry> =
        suspendTransaction {
            val now = Instant.now()
            values.map { (key, value) ->
                t.upsert(t.feature, t.scope, t.key) {
                    it[t.feature] = feature
                    it[t.scope] = scope
                    it[t.key] = key
                    it[t.value] = value
                    it[t.updatedAt] = now
                    it[t.updatedBy] = author
                }
                ConfigEntry(feature, scope, key, value, now.toEpochMilli(), author)
            }
        }

    /**
     * Deletes [key] and every key below it of [feature] in [scope]; writes [default] back as a
     * seeded default when given. Returns how many entries were deleted.
     */
    suspend fun reset(feature: String, scope: String, key: String, default: String?): Int = suspendTransaction {
        val affected = t.select(t.key)
            .where((t.feature eq feature) and (t.scope eq scope))
            .map { it[t.key] }
            .toList()
            .filter { it == key || it.startsWith("$key.") }

        val deleted = if (affected.isEmpty()) 0 else t.deleteWhere {
            (t.feature eq feature) and (t.scope eq scope) and (t.key inList affected)
        }

        if (default != null) {
            t.insertIgnore {
                it[t.feature] = feature
                it[t.scope] = scope
                it[t.key] = key
                it[t.value] = default
                it[t.updatedAt] = Instant.now()
                it[t.updatedBy] = ConfigEntry.DEFAULT_AUTHOR
            }
        }
        deleted
    }

    private fun toEntry(row: ResultRow) = ConfigEntry(
        feature = row[t.feature],
        scope = row[t.scope],
        key = row[t.key],
        value = row[t.value],
        updatedAt = row[t.updatedAt].toEpochMilli(),
        updatedBy = row[t.updatedBy],
    )
}
