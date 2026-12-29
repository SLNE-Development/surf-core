# Config store and feature switches

Plan: [surf-core-merge-plan.md §6, §9](surf-core-merge-plan.md). The configuration shared by servers
lives in one table owned by the microservice instead of YAML files on every server. Edits reach
every server at runtime through the change bus ([change-events.md](change-events.md)). Configs that
differ on every server are files there, see [Configs in files](#configs-in-files).

## Table

`"surf-core".config_entries` (schema from `SURF_CORE_SCHEMA_CORE`, default `surf-core`):

| Column | Type | Meaning |
|---|---|---|
| `feature` | varchar(64) | feature name (`tab`, `chat`, …; `features` for the feature switches) |
| `scope` | varchar(160) | `global`, `category:<category>` or `server:<server name>` |
| `key` | varchar(255) | dot-separated path into the feature's config (`header`, `spam.threshold`) |
| `value` | text | the value as JSON (`"text"`, `5`, `true`, `["a"]`, `{"a":1}`) |
| `updated_at` | timestamp | last write |
| `updated_by` | varchar(64) | player/console name, `default` for seeded defaults, `migration:<server>` |

Primary key `(feature, scope, key)`.

### Resolving

A server named `lobby01` in category `lobby` sees, per feature:

1. the defaults of the feature's config class (in the jar),
2. every `global` entry, then every `category:lobby` entry, then every `server:lobby01` entry;
   within a scope shallower keys first, so `formats.vip` overrides a stored `formats` object.
   Seeded defaults (global entries with `updated_by = default`, see below) are skipped.

Objects are merged key by key, everything else is replaced. So a stored object still gets keys
that were added to the defaults later.

### Defaults

Each server seeds the defaults of the configs it registers: one global entry per top-level key,
`updated_by = default`. Entries still marked `default` follow changed defaults of newer jars;
entries anyone edited are never touched by seeding.

Seeded entries only *show* the defaults (in `get`, `export` and a web interface); they are not
applied. Every server uses the defaults of its own jar, so during a rollout with two plugin
versions the effective value of a key nobody edited depends on the server's version, not on which
server started last. To apply a value network-wide, set it (any author other than `default`).
On a server that does not register the feature itself (e.g. `chat` on the proxy), the admin
commands (`get`, `export`, `import`) take the seeded entries as the defaults, so an export there
is complete and an import only writes the keys that really differ.

### Writing from outside (web interface)

Write the row(s), then publish a change so servers reload:

```sql
INSERT INTO "surf-core".config_entries (feature, scope, key, value, updated_at, updated_by)
VALUES ('tab', 'global', 'header', '"<red>Hello"', now(), 'web:alice')
ON CONFLICT (feature, scope, key) DO UPDATE SET value = excluded.value, updated_at = now(), updated_by = excluded.updated_by;
```

```
PUBLISH surf-core:changes '{"type":"config","feature":"tab","scope":"global","keys":["header"]}'
```

For `feature = 'features'` publish `{"type":"features","scope":…}` instead.

## On the servers

- **Start**: after RabbitMQ is connected and before any feature loads, the plugin loads every
  entry that applies to it (`ConfigRpcService.entriesFor`, 10 s timeout) and writes them to
  `plugins/surf-core-*/cache/config.json`. If the microservice is unreachable it starts from that
  file (or from the defaults if there is none) and retries the full load every 30 s. Only a full
  load ends the retry (a single feature reloaded by a change message does not); then it seeds the
  defaults, migrates legacy files that were used locally meanwhile and re-applies every config.
- **Resync**: change messages can be lost (pub/sub, Redis reconnects, the window between the
  first load and the subscription). Once the change bus is connected and then every 60 s the
  server compares its entries with the store and re-applies every feature that differs (logged as
  "was out of date (missed change message)"). The bus makes changes fast; the resync makes them
  certain.
- **Effective config**: `plugins/surf-core-*/cache/effective/<feature>[.<section>].json` shows what
  the server currently uses (written by the codec; read-only for humans).
- **Change**: a `config` message for a scope that applies reloads that feature's entries and
  updates its config objects at runtime (listeners re-render, e.g. the tab list).

## Commands

`/surfcore config …` (Paper, Minestom), `/surfcorevelocity config …` (Velocity); permission
`surf.core.admin.config.<action>`. Scope flag at the end: `--server <name>`, `--category <name>`,
`--global` (default). Only the end of the line is read as a flag, so a value may contain `--global`;
the value is taken as typed, spaces included.

| Command | Does |
|---|---|
| `get <feature> [path] [scope]` | effective value on this server and every entry touching the path |
| `set <feature> <path> <value> [scope]` | value as JSON, or text if it is not valid JSON (`set tab header <red>Hi`); checked against the config class when the feature runs on this server; a feature that neither runs here nor has entries in the store is refused (typo guard) |
| `reset <feature> <path> [scope]` | removes the entry (and deeper ones) in that scope; in `global` a top-level key is written back with the default |
| `export <feature> [scope]` | writes what a server in that scope sees to `plugins/surf-core-*/config-export/<feature>.yml` |
| `import <feature> [scope]` | reads that file and sets every top-level key that differs in that scope |

## Configs in files

These configs are YAML files in `plugins/surf-core-*/<feature>/` on each server, not in the store:

| Feature | File | Formerly in the store | Reload |
|---|---|---|---|
| `discord-link` (Paper) | `config.yml` | whole feature | `/surfcore discord-link reload` |
| `essentials` (Minestom: `/spawn`) | `config.yml` | section `minestom` | `/surfcore essentials reload` |
| `minimap` | `config.yml`, `xaero.yml`, `journeymap.yml`, `voxelmap.yml` | sections `config`, `xaero`, `journeymap`, `voxelmap` | `/surfcore minimap reload` |
| `playtime` | `config.yml` | whole feature | `/surfcore playtime reload` |
| `queue` (not the proxy) | `config.yml` | section `server` | `/surfcore queue reload` |
| `vanish` (Paper) | `config.yml` | whole feature | `/surfcore vanish reload` |

- **Missing file**: the server writes it with the values the store holds for it (global, category and
  server entries over the defaults). So the first start after the update takes over what was
  configured in 3.0 to 3.3, without the old `*.migrated` files. If the microservice is unreachable,
  the values of the cache are used in memory and the file is written once the store answers.
- **Existing file**: only the file counts; the store is not read.
- **Invalid file**: never overwritten. At the start the store's values are used until it is fixed, on
  a reload the previous values stay; the error is in the console.
- The old entries stay in the store, because servers that were not updated yet, and new servers
  without a file, still take their values from it. `/surfcore config …` refuses these paths.
- `/surfcore discord-link enable|disable|membership` write the file of that server.
- In code: `FileConfigs.register(...)` (core-client); list the feature in `FileConfigs.managed`.

## Feature switches (§6)

Entries of feature `features`: key = feature name, value `true`/`false`, usually per server or
category: `/surfcore config set features tab false --server lobby01`.

- Decided once at start-up (from the cache when the microservice is not reachable yet); a change
  takes effect on the next restart (the server logs it). When the start had no store and no cache
  (every feature at its default), the switches are checked again once the store answers; a
  difference is logged as SEVERE ("Restart the server to apply them") and counted in
  `surf_core_feature_switches_outdated_total`.
- A switched-off feature loads nothing (no commands, listeners, tasks, configs). Its API throws
  `FeatureDisabledException("tab is disabled on lobby01")`; `SurfFeatures.isEnabled("tab")` lets
  plugins check first.
- Exceptions: two parts of `settings` and `vanish` run on every platform regardless of the
  switches, because other features and the proxy read them: the settings cache sync
  (`SettingsRedisListener`) and the list of vanished players (`VanishedPlayers`), both registered
  by `SurfCoreClient.load`.
- A feature whose dependency is off refuses to start, with a log line naming the dependency
  (`FeatureDependencies` in core-client).
- `core` and `config` cannot be switched off. Every other feature defaults to on (discord-link's
  gate itself is off until enabled per server, see join-requirements.md).
- `/surfcore` lists only the features running on the server.
- Phase A's `features.yml` is imported once as `server:<name>` entries and renamed to
  `features.yml.imported`.

## Moving a feature's config into the store (phase C)

Keep the Configurate data class with its defaults and register it in the feature's `onLoad`:

```kotlin
object MaintenanceConfigHolder {
    lateinit var stored: StoredConfig<MaintenanceConfig>
        private set

    suspend fun init(dataPath: Path) {
        stored = ConfigStore.register("maintenance", legacyFile = dataPath.resolve("config.yml"))
        stored.onChange { /* re-apply what is cached */ }
    }
}

val maintenanceConfig get() = MaintenanceConfigHolder.stored.value
```

- Several config classes in one feature: pass `section = "<name>"` (values then live under that
  top-level key).
- `legacyFile`: the old YAML file; its non-default values are migrated once (global if nobody
  edited the key globally yet, otherwise `server:<name>`), then it is renamed `*.migrated`.
- Read `stored.value` on use (not once at start) so edits apply without a restart.
- Secrets never go into the store: read them from `SURF_CORE_<FEATURE>_<NAME>` environment
  variables.
- Tab is the reference: `core-client …/tab/config/tablist-configuration.kt`.
