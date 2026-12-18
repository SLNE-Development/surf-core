package dev.slne.surf.core.microservice.settings.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.db.migration.PostgresSql
import dev.slne.surf.core.microservice.db.migration.sqlMigration

/**
 * Versioned migrations of the settings schema ([CoreSchemas.settings]); see
 * `docs/schema-migrations.md`. Registered in [dev.slne.surf.core.microservice.db.migration.CoreMigrations].
 */
object SettingsMigrations {
    private val settings get() = PostgresSql.qualified(SettingsTable)
    private val entries get() = PostgresSql.qualified(SettingEntriesTable)

    /** The setting names and values are literals: a migration must not change with the code. */
    private const val LEGACY_BOLD = "'friend:highlight-bold'"
    private const val STYLE = "'friend:highlight-style'"

    val all = listOf(
        // #70: friend:highlight-bold (boolean) became friend:highlight-style (NONE, BOLD,
        // UNDERLINE; default BOLD). Players who turned the highlighting off get the style NONE;
        // everyone else keeps the default. The legacy setting and its values stay, older servers
        // still read and write them (clients keep both in step, FriendHighlightSettings).
        // The style is registered here already, because its values reference it and the clients
        // only register it once they start. Both statements skip what already exists.
        sqlMigration(
            CoreSchemas.settings, 1, "friend:highlight-bold off becomes friend:highlight-style NONE",
            "INSERT INTO $settings (name, default_value, created_at, updated_at) " +
                    "SELECT $STYLE, 'BOLD', now(), now() " +
                    "WHERE NOT EXISTS (SELECT 1 FROM $settings WHERE name = $STYLE)",
            "INSERT INTO $entries (setting_name, player_uuid, value, created_at, updated_at) " +
                    "SELECT $STYLE, legacy.player_uuid, 'NONE', now(), now() " +
                    "FROM $entries legacy " +
                    "WHERE legacy.setting_name = $LEGACY_BOLD AND lower(legacy.value) <> 'true' " +
                    "AND NOT EXISTS (SELECT 1 FROM $entries style " +
                    "WHERE style.setting_name = $STYLE AND style.player_uuid = legacy.player_uuid)",
        ),
    )
}
