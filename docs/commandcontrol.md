# commandcontrol

The former surf-commandcontrol, feature `commandcontrol` on Paper (plan §4, §9). A player sees
(command tree, tab completion) and runs only the commands of the **command groups** their
permissions allow; everything else answers like an unknown command (`commands.help.failed`).
Holders of `surf.core.commandcontrol.bypass` (operators, `*`) are not filtered.

## Where the groups live (decision)

The groups are **rows of their own table owned by the microservice**, not config store entries:
a group is a unit (name, permission, commands) that is created, replaced and deleted as a whole,
and the user decided that edits are announced as `commandcontrol` changes. Scoping works like the
config store (`global`, `category:<c>`, `server:<s>`), so a server gets the network-wide groups
plus its own allow-lists.

`"surf-core".command_control_groups` (schema from `SURF_CORE_SCHEMA_CORE`):

| Column | Type | Meaning |
|---|---|---|
| `scope` | varchar(160) | `global`, `category:<category>` or `server:<server name>` |
| `name` | varchar(64) | group name, `[a-z0-9_-]` |
| `permission` | varchar(255) | permission needed for the group; empty = everybody |
| `commands` | text | JSON array of labels without `/`, lowercase (`["msg","w"]`; `//wand` is `"/wand"`) |
| `updated_at` | timestamp | last write |
| `updated_by` | varchar(64) | player/console name, `default` for seeded defaults, `migration:<server>` |

Primary key `(scope, name)`.

### Resolving

Per group name the row of the most specific scope that applies to the server wins (server over
category over global). A row without commands switches the group off in that scope. A player may
use the union of the commands of every resulting group whose permission they hold (or that has no
permission). `allowSlashCommands` (config store, feature `commandcontrol`, default `false`) also
opens every `//…` command to everybody, as before.

Example: `/warp` only on the event servers, for everybody:

```
/surfcore commandcontrol set warp everybody warp warps --category event
```

### Defaults

On start the microservice seeds `CommandControlDefaults` (core-common) into `global`: one group
per surf-core command (player commands, essentials player commands, team commands, `/surfcore`, and
every top-level form of an admin action from `AdminShortcuts`: the essentials tools and the
network commands), each requiring that command's own permission node. So a fresh network shows every player exactly
the surf-core commands their LuckPerms group grants (for the default group the explicit player
command list of [command-migration.md](command-migration.md)) and nothing else. Seeded rows that nobody edited (`updated_by = default`) follow changed defaults
of newer versions; edited rows are never touched. Deleting a default group globally keeps it as an
edited row without commands, so it is not seeded again. Groups seeding inserted or refreshed are announced as one `commandcontrol`
change (scope `global`) once the change bus is connected, so running servers reload them.

## On the servers

- **Start** (feature load, after the config store): `CommandControlRpcService.groupsFor(server,
  category)` (10 s timeout); a copy goes to `plugins/surf-core-paper/cache/commandcontrol.json`.
  Without the microservice the server starts from that copy (on its very first start with no
  groups: only bypass holders see commands) and retries every 30 s.
- **Change**: a `commandcontrol` message whose `scope` applies (or without `scope`) reloads all
  groups of the server, declares their permissions (`CorePermissions.create`) and resends the
  command tree to every online player (on the player's own scheduler, so also on Folia). No restart.
- **Legacy file**: `plugins/surf-core-paper/commandcontrol/config.yml` (the phase A copy of the old
  plugin's config) is migrated once on the first start with the microservice reachable: a group
  nobody defined globally yet (or still a seeded default) goes to `global`, a group that differs
  from the global one to `server:<this server>`; `allow-slash-commands: true` becomes the config
  entry `commandcontrol.allowSlashCommands = true` for this server. Then the file is renamed
  `config.yml.migrated`. A custom `bypass-permission` is not migrated (logged): grant
  `surf.core.commandcontrol.bypass` instead.

## Filtering

- **Command tree** (`PlayerCommandSendEvent`, `MONITOR`): labels outside the player's groups are
  removed. The tree carries registered labels, so WorldEdit's `//wand` is the entry `/wand`, which
  matches the stored `"/wand"`.
- **Running** (`PlayerCommandPreprocessEvent`): checked on `LOWEST` (before other plugins run
  commands themselves) and once more on `HIGHEST` (after alias plugins rewrote the line). Commands
  another plugin already cancelled are left alone.
- **Tab completion** (serverbound suggestion packet): answered only when the label of the request,
  with or without the leading `/`, is allowed. Requests for the root (no space yet) are never
  answered for filtered players: the vanilla client completes labels from its filtered tree.
- Only the label is checked. Do not put commands that run other commands (`execute`, sudo-like
  commands) into a group: everything behind them would be reachable.

## Commands

`/surfcore commandcontrol …`, permission `surf.core.admin.commandcontrol.<action>`. The scope flag
goes at the end: `--server <name>`, `--category <name>`, `--global` (default).

| Command | Does |
|---|---|
| `list [scope]` | without a scope: the effective groups of this server (and where they come from); with a scope: the rows stored there |
| `set <group> <permission\|everybody> <commands...> [scope]` | creates or replaces the group in that scope |
| `add <group> <commands...> [scope]` | adds commands; a group not stored in that scope yet starts as a copy of the one this server uses |
| `remove <group> <commands...> [scope]` | removes commands from the group of that scope |
| `delete <group> [scope]` | deletes the group of that scope (a global default group is kept without commands) |
| `reload` | every server reloads its groups (after editing the table directly) |

The former `/commandcontrol` (`/commandhide`) reload command is gone.

## Writing from outside (web interface)

Write the row, then publish a change:

```sql
INSERT INTO "surf-core".command_control_groups (scope, name, permission, commands, updated_at, updated_by)
VALUES ('server:event01', 'warp', '', '["warp"]', now(), 'web:alice')
ON CONFLICT (scope, name) DO UPDATE SET permission = excluded.permission, commands = excluded.commands,
    updated_at = now(), updated_by = excluded.updated_by;
```

```
PUBLISH surf-core:changes '{"type":"commandcontrol","scope":"server:event01","groups":["warp"]}'
```

## Not covered

Minestom has no commandcontrol yet (plan §4 lists it for Paper and Minestom); the groups and
`CommandControlStore` (core-client) are platform-neutral, only the filtering listeners are Paper's.
