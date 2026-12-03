package dev.slne.surf.core.microservice

import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Schema
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Table
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.SchemaUtils

/**
 * PostgreSQL schema names of the features hosted by [CoreMicroservice].
 *
 * The features used to be separate microservices sharing one PostgreSQL database, each with its own
 * schema selected through its own `SURF_DATABASE_SCHEMA`. The merged [CoreMicroservice] has only
 * one `DatabaseApi` and therefore one `SURF_DATABASE_SCHEMA`, so every feature table is
 * schema-qualified with the value from this object instead (for example
 * `"surf-chat.chat_histories"`), keeping each table in the schema it lived in before.
 *
 * **These values MUST match the `SURF_DATABASE_SCHEMA` values of the old, separate deployments.**
 * If they do not, the feature starts against an empty schema: its tables are created fresh there
 * and the existing data is silently ignored. Override a default with the matching environment
 * variable:
 *
 * | Feature                                        | Default               | Environment variable             |
 * |------------------------------------------------|-----------------------|----------------------------------|
 * | core (player registry, history, translations)  | `surf-core`           | `SURF_CORE_SCHEMA_CORE`          |
 * | chat                                           | `surf-chat`           | `SURF_CORE_SCHEMA_CHAT`          |
 * | clan                                           | `surf-clan`           | `SURF_CORE_SCHEMA_CLAN`          |
 * | friends                                        | `surf-friends`        | `SURF_CORE_SCHEMA_FRIENDS`       |
 * | shrieker                                       | `surf-shrieker`       | `SURF_CORE_SCHEMA_SHRIEKER`      |
 * | settings                                       | `surf-settings`       | `SURF_CORE_SCHEMA_SETTINGS`      |
 * | playtime                                       | `surf-playtime`       | `SURF_CORE_SCHEMA_PLAYTIME`      |
 * | deathmessages                                  | `surf-death-messages` | `SURF_CORE_SCHEMA_DEATHMESSAGES` |
 * | transaction (accounts, currencies, balances)   | `surf-transaction`    | `SURF_CORE_SCHEMA_TRANSACTION`   |
 *
 * The variables are read once, when this object initializes, which happens before any table
 * object initializes because the table names reference it. Changing them requires a restart.
 *
 * Names must be lowercase and must not contain `.` or `"`: Exposed lower-cases the whole
 * schema-qualified table name on PostgreSQL and splits it at the last `.`, so anything else would
 * address a different schema than the one configured.
 */
object CoreSchemas {
    val core: String = schema("SURF_CORE_SCHEMA_CORE", "surf-core")
    val chat: String = schema("SURF_CORE_SCHEMA_CHAT", "surf-chat")
    val clan: String = schema("SURF_CORE_SCHEMA_CLAN", "surf-clan")
    val friends: String = schema("SURF_CORE_SCHEMA_FRIENDS", "surf-friends")
    val shrieker: String = schema("SURF_CORE_SCHEMA_SHRIEKER", "surf-shrieker")
    val settings: String = schema("SURF_CORE_SCHEMA_SETTINGS", "surf-settings")
    val playtime: String = schema("SURF_CORE_SCHEMA_PLAYTIME", "surf-playtime")

    /** The former surf-deathmessages plugin's schema (it connected to the database itself). */
    val deathMessages: String = schema("SURF_CORE_SCHEMA_DEATHMESSAGES", "surf-death-messages")

    /** The former surf-transaction microservice's schema. */
    val transaction: String = schema("SURF_CORE_SCHEMA_TRANSACTION", "surf-transaction")

    private fun schema(envVar: String, default: String): String {
        val name = System.getenv(envVar)?.trim()?.takeIf { it.isNotEmpty() } ?: default
        require(name == name.lowercase()) { "$envVar must be lowercase, got '$name'" }
        require('.' !in name && '"' !in name) { "$envVar must not contain '.' or '\"', got '$name'" }
        return name
    }
}

/**
 * Creates [schema] if it does not exist yet, then the missing [tables] in it.
 * Must be called inside a transaction; commits it (`SchemaUtils` does).
 *
 * Only tables that do not exist yet are created, in the form their table objects describe. Columns,
 * indexes and constraints added to an existing table are not; those need a versioned migration
 * (see [dev.slne.surf.core.microservice.db.migration.CoreMigrations] and `docs/schema-migrations.md`).
 */
suspend fun createSchemaWithTables(schema: String, vararg tables: Table) {
    SchemaUtils.createSchema(Schema(schema))
    SchemaUtils.create(*tables)
}
