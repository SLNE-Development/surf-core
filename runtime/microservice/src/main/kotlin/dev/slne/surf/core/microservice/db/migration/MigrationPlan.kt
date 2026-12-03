package dev.slne.surf.core.microservice.db.migration

/**
 * What [SchemaMigrationRunner] does for one schema, computed without database access so it can be
 * unit-tested.
 *
 * @property schema the schema
 * @property pending migrations not recorded in `schema_version` yet, in ascending version order
 * @property outOfOrder the [pending] migrations whose version is below the highest applied one.
 *   They still run (every migration is idempotent), but this usually means two branches picked the
 *   same range of numbers, so it is logged.
 * @property unknownApplied versions recorded in `schema_version` that this build does not know,
 *   i.e. the database was migrated by a newer build. Logged; the microservice still starts.
 * @property renamed known migrations whose version is applied, but with a different description
 *   than in this build. Almost always a numbering clash: the database ran another branch's
 *   migration under that number, so this one was **not** applied. Logged as an error; needs a
 *   manual check (see `docs/schema-migrations.md`).
 */
data class MigrationPlan(
    val schema: String,
    val pending: List<SchemaMigration>,
    val outOfOrder: List<SchemaMigration>,
    val unknownApplied: List<Int>,
    val renamed: List<SchemaMigration> = emptyList(),
) {
    companion object {
        /**
         * Plans the migrations of [schema] given the versions already [applied].
         *
         * @param migrations the known migrations of [schema]; validated with [validate]
         * @param appliedDescriptions the recorded description per applied version, if known
         */
        fun of(
            schema: String,
            migrations: List<SchemaMigration>,
            applied: Set<Int>,
            appliedDescriptions: Map<Int, String> = emptyMap(),
        ): MigrationPlan {
            val own = migrations.filter { it.schema == schema }
            validate(own)

            val known = own.map(SchemaMigration::version).toSet()
            val highestApplied = applied.maxOrNull() ?: 0
            val pending = own.filter { it.version !in applied }.sortedBy(SchemaMigration::version)

            return MigrationPlan(
                schema = schema,
                pending = pending,
                outOfOrder = pending.filter { it.version < highestApplied },
                unknownApplied = applied.filter { it !in known }.sorted(),
                renamed = own.filter { migration ->
                    val recorded = appliedDescriptions[migration.version]
                    recorded != null && recorded != migration.description
                }.sortedBy(SchemaMigration::version),
            )
        }

        /**
         * Fails if two [migrations] share a schema and a version. Running it over every registered
         * migration (see [CoreMigrations]) turns a numbering clash between two merged branches into
         * a test and startup failure instead of a silently skipped migration.
         */
        fun validate(migrations: List<SchemaMigration>) {
            val duplicates = migrations
                .groupBy { it.schema to it.version }
                .filterValues { it.size > 1 }
                .values

            require(duplicates.isEmpty()) {
                "Duplicate schema migration versions: " + duplicates.joinToString("; ") { clash ->
                    clash.joinToString(" / ")
                }
            }
        }
    }
}
