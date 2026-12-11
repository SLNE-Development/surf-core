package dev.slne.surf.core.microservice.db.migration

import dev.slne.surf.core.microservice.player.table.PlayerMigrations
import dev.slne.surf.core.microservice.playtime.db.PlaytimeMigrations
import dev.slne.surf.core.microservice.settings.table.SettingsMigrations
import dev.slne.surf.core.microservice.transaction.db.TransactionMigrations

/**
 * Every versioned [SchemaMigration] of the microservice, run by [SchemaMigrationRunner] after all
 * modules created their tables. Add a feature's list here when it gets its first migration; see
 * `docs/schema-migrations.md`.
 *
 * Schemas are migrated in the order they first appear here, each in ascending version order.
 */
object CoreMigrations {
    val all: List<SchemaMigration>
        get() = PlayerMigrations.all +
                TransactionMigrations.all +
                PlaytimeMigrations.all +
                SettingsMigrations.all
}
