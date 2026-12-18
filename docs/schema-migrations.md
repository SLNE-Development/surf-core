# Schema migrations

The surf-core microservice owns its PostgreSQL tables. They are described as Exposed table objects
(`runtime/microservice/.../<feature>/.../*Table.kt`) and created at startup with
`SchemaUtils.create`. That call **only creates tables that do not exist yet**. For an existing table
it does nothing: no new columns, no indexes, no foreign keys, no check constraints, no type changes.
Production tables come from the predecessor projects, so every change to an existing table needs a
**versioned migration**.

surf-database-r2dbc 2.3.5 (the latest published version) ships no migration tool, so the
microservice has a small runner of its own:
`runtime/microservice/src/main/kotlin/dev/slne/surf/core/microservice/db/migration/`.

## How it works

Startup (`CoreMicroservice.onBootstrap`) runs, in one bootstrap transaction:

1. `BootstrapLock`: a PostgreSQL session advisory lock, so two instances starting at once run the
   bootstrap one after the other.
2. `createTables()` of every module: schemas, missing tables, seeds, and the old idempotent
   legacy repairs (clan UUID columns, clan invite opt-outs, ignore list foreign keys). Not atomic:
   `SchemaUtils` commits along the way.
3. `SchemaMigrationRunner.migrate(CoreMigrations.all)`: for every schema that has migrations, in
   the order the schemas first appear in `CoreMigrations.all`:
   - creates `"<schema>".schema_version (version integer PRIMARY KEY, description text,
     applied_at timestamptz)` if missing,
   - reads the applied versions,
   - runs every missing migration in ascending version order; each migration and its
     `schema_version` row are committed together. A failing migration is rolled back and aborts
     the startup; the ones before it stay applied. The runner wraps each migration in its own
     explicit `BEGIN` ... `COMMIT` (`ROLLBACK` on failure): the Exposed bootstrap transaction
     cannot provide this, because after its first commit the connection runs in autocommit mode.
   It logs every applied migration, `Schema <name> is up to date (version N)` otherwise, and warns
   about versions the database has but the build does not know (database migrated by a newer
   build) and about missing versions below the highest applied one. If a version is recorded with
   a different description than the build's migration of that number, it logs an error: that
   migration was **not** applied (see "Two branches, same number").

**Baseline (version 0)** is what step 2 produces: the tables as their table objects describe them
when they are created, plus the legacy repairs. There is no dump of the production schema in the
repository; a migration must therefore not assume more about an existing table than "it has the
columns its table object had before the migration".

## Adding a migration

1. **Change the table object** to the new state (new column, `check(...)`, ...), so a fresh
   database gets it from `SchemaUtils.create`. **Indexes**: either keep them in the migration only
   (as the player history indexes do; the migration also runs on fresh databases), or declare them
   in the table object with `customIndexName` set to exactly the name the migration uses. A plain
   `index(...)` gets an Exposed-generated name, and a fresh database would end up with two
   identical indexes.
2. **Add the migration** to the feature's migration object, or create one next to its tables when
   the feature has none yet:

   ```kotlin
   object SettingsMigrations {
       private val entries get() = PostgresSql.qualified(SettingEntriesTable)

       val all = listOf(
           sqlMigration(
               CoreSchemas.settings, 1, "settings_entries: index by player",
               "CREATE INDEX IF NOT EXISTS settings_entries_player_idx ON $entries (player_uuid)",
           ),
       )
   }
   ```

   - `schema`: always a `CoreSchemas` value, never a literal, because the schema names are
     configurable.
   - `version`: the next free number **of that schema**, starting at 1. Versions are per schema,
     not per feature: the core schema is shared by the player registry (`PlayerMigrations`), the
     config store, the translations and commandcontrol, so look at every migration of the schema
     in `CoreMigrations.all` before picking a number.
   - `description`: short; it is stored in `schema_version` and logged.
   - Address tables with `PostgresSql.qualified(Table)` (quotes the hyphenated schema names).
3. **Register** a new migration object in `CoreMigrations.all` (once per feature). Keep features
   whose migrations depend on another feature's tables after it.
4. **Add a test** next to the existing ones (`TransactionMigrationsTest` checks the SQL of a
   migration); `CoreMigrationsTest` checks unique and contiguous versions and idempotent DDL for
   all registered migrations.
5. If the change affects operation (long lock, data rewrite), mention it in
   `docs/deployment-checklist.md`.

### Rules for the SQL

- **Idempotent.** Use `IF NOT EXISTS` / `IF EXISTS` (`ADD COLUMN IF NOT EXISTS`,
  `CREATE INDEX IF NOT EXISTS`, `DROP CONSTRAINT IF EXISTS`), or a `DO` block that checks
  `information_schema`/`pg_catalog` first. On a fresh database `SchemaUtils.create` already built
  the table in its new form, and production may have hand-made indexes.
- **Raw SQL only** (`sqlMigration(...)` or `SchemaMigration(...) { exec(...) }`). Never call
  `SchemaUtils` inside a migration: it commits on its own and would separate the migration from its
  version row. For the same reason, never put transaction-control statements
  (`BEGIN`, `COMMIT`, `ROLLBACK`, `SAVEPOINT`) in a migration; a `DO $$ BEGIN ... END $$` block is
  fine, its `BEGIN` is PL/pgSQL. Do not catch a failed statement inside a hand-written body
  either: the transaction is aborted, the runner's `COMMIT` then silently rolls it back, and the
  migration would be logged as applied without being recorded.
- **Never edit or renumber a released migration.** Fix mistakes with a new one.
- **New columns** on existing tables must be nullable or have a default.
- **Constraints on existing data** (`NOT NULL`, `CHECK`, `UNIQUE`, foreign keys) can fail on
  legacy rows. Clean the data in the same migration first, or add the constraint `NOT VALID` and
  validate it in a later migration.
- **No `CREATE INDEX CONCURRENTLY`**: it cannot run inside a transaction. A plain `CREATE INDEX`
  blocks writes to the table while it builds. The starting instance has not registered its RPC
  services yet, but an instance that is already running keeps writing and waits for the lock, so
  keep migrations on large tables short and deploy them with the network stopped.
- Name indexes and constraints explicitly, `<table>_<columns>_idx` / `<table>_<what>_check`, at most
  63 characters (PostgreSQL truncates longer names).

### Two branches, same number

Branches that each add migration N to the same schema conflict on merge. `CoreMigrationsTest`
fails on the duplicate (and at startup `MigrationPlan.validate` refuses to run). Renumber the
migration of the branch that merges **later** to the next free version.

If the renumbered migration already ran against some database under its old number N, that
database has N recorded and will **skip** the other branch's migration N. The runner notices
because the recorded description differs and logs an error naming both. Repair such a database by
hand: run the skipped migration's SQL (it is idempotent), then
`UPDATE "<schema>".schema_version SET description = '<description in the build>' WHERE version = N`;
the renumbered migration then runs under its new number and does nothing. Avoid this by only
running migrations from merged branches against shared databases.

## Applied migrations

| Schema                            | Version | Change                                                                               |
|-----------------------------------|---------|--------------------------------------------------------------------------------------|
| `surf-core` (`CoreSchemas.core`)  | 1       | Indexes `(surf_player_uuid, last_seen DESC)` on the name, IP and skin histories; `surf_players (lower(name), last_seen DESC NULLS LAST)` |
| `surf-transaction`                | 1       | `currencies.enabled` and `currencies.transferable` (formerly added on every start)   |
| `surf-transaction`                | 2       | Ledger foreign keys of `transactions` (`sender_account`, `receiver_account`, `currency`) `ON DELETE RESTRICT` instead of `CASCADE`, named `transactions_*_fkey` |
| `surf-transaction`                | 3       | Unique index `accounts_account_id_key` on `accounts (account_id)`                     |
| `surf-transaction`                | 4       | Covering index `transactions_balance_idx` for the balance sum                         |
| `surf-playtime`                   | 1       | New table `playtime_payouts` (paid-out playtime per player, server and payout kind) with the unique index `(player_uuid, server_name, kind)` |
| `surf-playtime`                   | 2       | Index `playtime_sessions (end_time)` for the playtime of a time window (top lists)   |
| `surf-settings`                   | 1       | Registers `friend:highlight-style` (default `BOLD`) and gives every player who turned `friend:highlight-bold` off the style `NONE`; the legacy setting and its values stay |
| `surf-playtime`                   | 3       | Nullable `server_id` on `playtime_sessions` and `playtime_payouts` (stable server name; `NULL` marks rows keyed by a display name) and partial indexes `playtime_*_legacy_server_idx` (SPV-04) |

New tables need no migration: `"surf-core".server_catalog` (3.1, the persistent server catalog)
is created by `SchemaUtils.create`.

### SPV-04: playtime keyed by the server name

Until 3.0 `server_name` of `playtime_sessions` and `playtime_payouts` held the server's display
name. Since 3.1 it holds the stable name (`serverName` of the server's `config.yml`), and so does
`server_id`; `server_id IS NULL` marks a row still keyed by a display name. The mapping cannot be
done in the migration (the database does not know which display name belongs to which server):
every backend server maps its rows when it registers in the server catalog
(`PlaytimeServerKeys.mapLegacy`, called by `ServerCatalogRpcService.saveServer`), including rows a
not yet updated server wrote after the migration. If two servers shared a display name, the
first to register gets its rows. A legacy payout mark that collides with a new mark of the same
player and kind keeps the higher value.

Rows of a display name no server registers with any more keep it (they still count, under that
name). To map them by hand, with the network stopped:

```sql
UPDATE "surf-playtime".playtime_sessions SET server_name = '<name>', server_id = '<name>'
 WHERE server_id IS NULL AND server_name = '<old display name>';
-- payouts: only where no mark of the same player and kind exists for '<name>' yet
UPDATE "surf-playtime".playtime_payouts p SET server_name = '<name>', server_id = '<name>'
 WHERE server_id IS NULL AND server_name = '<old display name>'
   AND NOT EXISTS (SELECT 1 FROM "surf-playtime".playtime_payouts q
                   WHERE q.player_uuid = p.player_uuid AND q.kind = p.kind AND q.server_name = '<name>');
```

## Not covered

- The legacy repairs in `createTables()` (clan UUID columns, clan invite opt-outs, ignore list
  foreign keys) predate the runner and still run on every start; they are idempotent.
- `public.account` belongs to the website and is never migrated by the microservice.
- The runner does not compare the database with the table objects. To see what Exposed would
  change, run `SchemaUtils.statementsRequiredToActualizeScheme(...)` against a copy of the
  production database.
