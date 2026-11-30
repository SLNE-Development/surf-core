package dev.slne.surf.core.microservice.i18n.table

import dev.slne.surf.core.microservice.PlayerSchemas
import dev.slne.surf.database.columns.time.offsetDateTime
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Table

/**
 * One text per language and key, see `docs/translations.md`.
 *
 * [edited] tells seeded defaults (`false`) from texts somebody changed (`true`): on start the
 * microservice inserts missing keys and refreshes unedited texts whose default in the jar changed,
 * but never touches an edited text. Whoever edits this table directly (a web interface) must set
 * [edited] to `true` and announce the change on `surf-core:changes` (`docs/change-events.md`).
 */
object TranslationsTable : Table("${PlayerSchemas.core}.translations") {
    val language = varchar("language", 16)
    val key = varchar("key", 255)
    val text = text("text")
    val edited = bool("edited").default(false)
    val updatedAt = offsetDateTime("updated_at")

    override val primaryKey = PrimaryKey(language, key)
}
