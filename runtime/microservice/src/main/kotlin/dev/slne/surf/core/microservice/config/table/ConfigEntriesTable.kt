package dev.slne.surf.core.microservice.config.table

import dev.slne.surf.core.microservice.PlayerSchemas
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Table
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.javatime.timestamp

/**
 * The config store: one row per (feature, scope, key). `value` holds JSON text, `scope` is
 * `global`, `category:<c>` or `server:<s>`, `key` a dot-separated path into the feature's config.
 * Documented for other writers (a web interface) in `docs/config-store.md`.
 */
object ConfigEntriesTable : Table("${PlayerSchemas.core}.config_entries") {
    val feature = varchar("feature", 64)
    val scope = varchar("scope", 160)
    val key = varchar("key", 255)
    val value = text("value")
    val updatedAt = timestamp("updated_at")
    val updatedBy = varchar("updated_by", 64)

    override val primaryKey = PrimaryKey(feature, scope, key)

    init {
        index("idx_config_entries_scope", false, scope)
    }
}
