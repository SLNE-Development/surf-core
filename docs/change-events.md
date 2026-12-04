# Change events (`surf-core:changes`)

Everything in surf-core that can be edited outside the game (config entries, feature switches,
translations, commandcontrol groups, …) announces a change on **one plain Redis pub/sub channel**:

```
surf-core:changes
```

The payload is a UTF-8 JSON object. It is not a surf-redis event (those are bound to Kotlin class
names), so anything that can talk to Redis can publish: a web interface edits the database, then
runs

```
PUBLISH surf-core:changes '{"type":"config","feature":"tab","scope":"global"}'
```

and every server reloads the affected part. The microservice publishes exactly the same messages
after edits made in game (`/surfcore config set …`), so there is one code path.

## Rules for every message

- A JSON object with a string field **`type`** (non-empty). Messages that are not an object or
  have no string `type` are ignored with a warning.
- Unknown fields are ignored, so new optional fields can be added without breaking older servers.
  Removing or renaming a field, or changing its meaning, needs a new `type`.
- Messages are hints to reload, not the data itself: receivers read the current state from the
  database (through the microservice). Publishing a message twice is harmless.
- Pub/sub has no delivery guarantee: a server that is down or reconnecting misses messages. For
  `config` and `features` the servers heal that themselves: they compare their entries with the
  store once the bus is connected and every 60 s afterwards ([config-store.md](config-store.md#on-the-servers)).
  Other types (translations, …) are read in full on the next start.

Common field types used below:

| Name | JSON | Meaning |
|---|---|---|
| scope | string | `global`, `category:<category>` or `server:<server name>` (server and category names as in the server's `config.yml`) |
| feature | string | feature name as on the plugins (`tab`, `chat`, `clan`, …, `features` for the switches) |

## In Kotlin

```kotlin
Changes.subscribe(ChangeTypes.CONFIG) { change -> reload(change.string("feature")) }
Changes.publish(ChangeTypes.config("tab", "global", listOf("header")))
Changes.publish("my-type") { put("id", JsonPrimitive(42)) }
```

`dev.slne.surf.core.core.common.change.Changes` (core-common, so clients and the microservice use
the same code). Clients connect it with their Redis connection after it is up
(`SurfCoreClient.connectRedis`), the microservice right after its own Redis connection.

## Message types

### `config`

A config entry of a feature changed in the config store (`config_entries`, see
[surf-core-merge-plan.md §9](surf-core-merge-plan.md)).

```json
{"type": "config", "feature": "tab", "scope": "server:lobby01", "keys": ["header", "footer"]}
```

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "type": "object",
  "required": ["type", "feature", "scope"],
  "properties": {
    "type": {"const": "config"},
    "feature": {"type": "string", "minLength": 1},
    "scope": {"type": "string", "pattern": "^(global|category:.+|server:.+)$"},
    "keys": {"type": "array", "items": {"type": "string"}, "description": "Changed paths (dot-separated, e.g. header or formats.default). Missing: anything of the feature may have changed."}
  }
}
```

Receivers: every server whose scope matches (`global`, its own category, its own server name)
reloads the entries of `feature` from the microservice, updates its cache file and applies the new
values without a restart. Other servers ignore the message.

### `features`

A feature switch changed. Switches are entries of the pseudo-feature `features` in the config
store (key = feature name, value = `true`/`false`).

```json
{"type": "features", "scope": "server:lobby01", "features": ["tab"]}
```

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "type": "object",
  "required": ["type", "scope"],
  "properties": {
    "type": {"const": "features"},
    "scope": {"type": "string", "pattern": "^(global|category:.+|server:.+)$"},
    "features": {"type": "array", "items": {"type": "string"}, "description": "Switched features. Missing: any switch may have changed."}
  }
}
```

Receivers: matching servers refresh their cache file and log which features change **on the next
restart**. A feature is never loaded or unloaded at runtime.

### `translation`

Texts of one language changed in the table `"surf-core".translations` (`docs/translations.md`).
Published by the microservice after `/surfcore i18n set` (one key) and `/surfcore i18n reload`
(one message per language without `keys`), after seeding a plugin's defaults (`seedDefaults`,
the inserted and refreshed keys per language, `docs/translations.md` §9), and by anything that
edits the table directly.

```json
{"type": "translation", "language": "de", "keys": ["friends.add.sent"]}
```

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "type": "object",
  "required": ["type", "language"],
  "properties": {
    "type": {"const": "translation"},
    "language": {"type": "string", "enum": ["de", "en"]},
    "keys": {"type": "array", "items": {"type": "string"}, "description": "Changed keys. Missing or empty: every text of the language may have changed."}
  }
}
```

Receivers: every server (Paper, Minestom, Velocity) fetches the named texts of that language from
the microservice and uses them for the next message; a key without a stored text falls back to the
jar's default (surf-core's or a registered plugin's). Builder: `ChangeTypes.translation(language, keys)`.

### `commandcontrol`

commandcontrol groups changed in the table `"surf-core".command_control_groups`
([commandcontrol.md](commandcontrol.md)). Published by the microservice after every edit through
`/surfcore commandcontrol …` and after `/surfcore commandcontrol reload` (global, without `groups`).

```json
{"type": "commandcontrol", "scope": "server:event01", "groups": ["warp"]}
```

```json
{
  "$schema": "https://json-schema.org/draft/2020-12/schema",
  "type": "object",
  "required": ["type"],
  "properties": {
    "type": {"const": "commandcontrol"},
    "scope": {"type": "string", "pattern": "^(global|category:.+|server:.+)$", "description": "Scope of the changed rows. Missing: every server reloads."},
    "groups": {"type": "array", "items": {"type": "string"}, "description": "Changed group names. Missing: any group of the scope may have changed."}
  }
}
```

Receivers: every Paper server whose scope matches reloads all its groups from the microservice and
resends the command tree to its players. Builder: `ChangeTypes.commandControl(scope, groups)`.

## Adding a type

1. Pick a short lowercase `type` and add a constant (and a builder if it has fields) to
   `ChangeTypes`.
2. Document it here with an example and its JSON schema.
3. Subscribe on the clients, publish from the microservice after the database write.
