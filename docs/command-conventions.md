# Command conventions

Every command of surf-core follows these rules, on Paper, Minestom and Velocity alike.

## 1. Three kinds of commands

| Kind | Who | Where | Permission |
|------|-----|-------|------------|
| Player | every player | one root command per feature (`/friend`, `/clan`, …) plus a few short aliases | `surf.core.command.<feature>[.<sub>]` |
| Team | staff in game (moderation tools used while playing) | own root command | `surf.core.team.<name>` |
| Admin | administration, maintenance, debugging | **only** below `/surfcore` (exceptions: the essentials tools and network commands, see below) | `surf.core.admin.<feature>.<action>` |

- **Admin** means: reloads, cache resets, recalculations, debug switches, server-wide toggles,
  lookups in stored data, deleting other people's data, pausing queues. All of it lives under one
  command: `/surfcore <feature> <action> [arguments]`. There are no other admin roots
  (`/playtimeadmin`, `/surftab`, `/surfchat`, `/surfcontentcreator`, `/minimapcompanion`,
  `/squeue`, `/squeue-velocity`, `/surfsocial`, `/clan admin …` are gone).
- **Team** commands are the moderation tools staff use while playing. These stay top level:
  `/vanish` (`/v`), `/teamchat` (`/tc`) and every tool of `/surfcore essentials` (team and admin
  nodes alike) under its former surf-essentials label, its old aliases and its action name
  (`/fly`, `/heal`, `/restart`, `/god`, `/speed`, `/teleportrandom` `/tpr`, `/teleporttop` `/tptop`
  `/top`, `/teleportoffline` `/tpo` `/tpoff`, `/gamemodeoffline` `/gmo`, `/skin`, `/world`, …; the
  full list is in [command-migration.md](command-migration.md), "Essentials commands"). Each has a
  long form below `/surfcore` (`/surfcore vanish toggle|spectate`, `/surfcore chat teamchat`,
  `/surfcore essentials <action>`) and needs only its own node, not `surf.core.admin`. The labels
  of these top-level forms are kept in one table (`AdminShortcuts`, core-common) that Paper,
  Minestom and the commandcontrol defaults read; it also holds the network commands of the former
  surf-core 2.x (`/nlist`, `/ninfo`, `/nsend`, `/nserver`, `/nmaxplayers`, `/lastseen`,
  `/nbroadcast`, `/ntp` for `/surfcore network …`). Every other team tool lives below
  `/surfcore <feature>` only, e.g. `/surfcore chat spy …` and `/surfcore chat slowchat …` (plan §3,
  "Where team and admin commands live", amended in 3.3).
- **Player** commands are everything a normal player uses.

## 2. `/surfcore`

- `/surfcore` alone lists the features the sender may administrate on this platform;
  `/surfcore <feature>` lists that feature's actions. A feature or action the sender lacks the
  permission for is not shown and not suggested.
- Each platform registers the subtrees of the features it hosts; a feature contributes its subtree
  through its runtime feature object.
- Velocity uses **`/surfcorevelocity`** with the Velocity features (core, clan, config,
  connection, i18n, join, maintenance, queue, settings). A proxy command with the same name as a backend command could not be run in game,
  because the backend's command would take precedence, so proxy commands never share a name with
  a Paper or Minestom command.
- Actions that make sense without a player (reloads, recalculations, queue control) accept the
  console as sender.
- Every feature with a config has `/surfcore <feature> reload`.

### Platform adapters

The command conventions are implemented once in core-client (`runServiceCall`,
`runReportedCommand`, `CommandOutcome`, `Toggle`, `CONFIRMATION_LIFETIME`, `AdminCommandHelp`);
each platform keeps a thin CommandAPI binding (`failCommand`, `serviceCall`, `anyExecutorSuspend`,
`reportedCommand`, `reply`, `playerClickEvent`, `ToggleArgument`, `*AdminAction`,
`*AdminCommand.register`). The bindings behave the same, with these deliberate exceptions:

| Point | Paper | Velocity | Minestom |
| --- | --- | --- | --- |
| Command text in error reports | `fullInput()` (with label) | `fullInput()` (with label) | the raw arguments (surf-api's Minestom arguments carry no label) |
| Admin root | `/surfcore` | `/surfcorevelocity` | `/surfcore` |
| Confirmation buttons | `CONFIRMATION_LIFETIME` | `CONFIRMATION_LIFETIME` | `CONFIRMATION_LIFETIME` |

All three build the admin tree from `adminSubtrees()` (default: `adminActions()` below the
feature id).

## 3. Player commands

- One root per feature; the root alone shows the same styled help: one line per subcommand the
  sender may use, with arguments and a short German description.
- Subcommand verbs are the same everywhere: `add`, `remove`, `list`, `info`, `accept`, `deny`,
  `revoke`, `create`, `delete`, `leave`, `invite`, `kick`, `promote`, `demote`, `toggle`. No
  synonyms (`decline` → `deny`, `show` → `info`).
- Short aliases exist only for the most used actions and are listed in the help: `/msg`
  (`/dm`, `/w`, `/whisper`, `/tell`, `/pm`), `/r`, `/cc` and `/clanchat` (= `/clan chat`),
  `/pt` (= `/playtime`). `/friend` has no short forms.
- Arguments look the same everywhere: a player argument suggests players online in the network
  (names, case-insensitive), a clan argument suggests clan tags, pages are `[page]`.
- Argument names are English everywhere (`<player>`, `[page]`, `<server>`, `[priority]`); on/off
  arguments accept and suggest only `on` and `off`.
- Vanished players stay hidden: every player argument is one of the vanish-aware arguments of
  `surf-core-api-<platform>` (`playerArgument`, `offlinePlayerArgument`) or the platform's local
  `visibleLocalPlayerArgument`, all deciding through `SurfCoreApi.canSee` (`PlayerVisibility` in
  core-client). A vanished player is only suggested to themself, to senders with
  `surf.core.vanish.bypass` (or a high enough vanish priority) and to the console; for everybody
  else, typing their name behaves exactly as for an offline or unknown player. Never use entity
  selectors or name lookups that bypass these arguments. Where a vanilla-style command needs a
  selector (`@a`, `@e[…]`) on Paper, use the `visibleEntitySelectorArgument…` variants
  (`paper/command/visible-selector-arguments.kt`): they drop the players the sender (for
  `execute as …` the caller) may not see before the selector's sort and limit choose: when vanilla
  picked a hidden player (`@p`, `@r`, `@n`, `limit=…`), the selector is resolved again with
  `name=!"<hidden>"` added, so `@r` picks another visible player and `limit=3` still returns three.
  They fail with vanilla's "No player was found" only when nothing but such players matched. On
  that second resolution an entity named exactly like a hidden player is left out too. Lists of local players (`/list`, `/surfcore essentials tpr`) filter
  through the same rule.
- Destructive actions (`/clan delete`, `/clan leave`, `/friend remove`) ask for confirmation with a
  clickable button.

## 4. Messages

- All player-facing messages are translation keys with a German and an English text
  ([translations.md](translations.md)), shown in the player's language. Their prefixes and colours
  are surf-api's (`<success-prefix/>` / `<error-prefix/>` / `<info-prefix/>`, `<var>` …, the same as
  `appendSuccessPrefix` / `variableValue` … of the message builder), so prefix, colours and tone
  are the same in every feature. Success uses the success prefix, failures the error prefix,
  neutral information the info prefix.
- The same situation produces the same text in every feature: unknown player, no permission,
  player not online, missing argument, cooldown.
- Errors abort the command (`throw CommandAPI.failWithString(...)` / the shared `failCommand`).

## 5. Permissions

`surf.core.command.<feature>[.<sub>]` for player commands, `surf.core.team.<name>` for team
commands, `surf.core.admin.<feature>.<action>` for admin actions (`surf.core.admin` to see
`/surfcore` at all). Other permissions a feature checks (bypasses, extra visibility) are
`surf.core.<feature>.<name>`. All permission nodes of a feature are declared in its group of
`CorePermissions` (see below).

### The permission registry

Every node is declared through one registry in `core-common`
(`dev.slne.surf.core.core.common.permission`), on every platform:

```kotlin
interface SurfPermissionRegistry {
    fun create(node: String): String   // declares the node, returns it; idempotent
    val nodes: Set<String>
}

object CorePermissions : SurfPermissionRegistry by permissionRegistry() {
    object Chat {
        val TEAM_TEAMCHAT = create("surf.core.team.teamchat")
    }
}

withPermission(CorePermissions.Chat.TEAM_TEAMCHAT)
```

- **Adding a feature**: add a nested `object <Feature>` to `CorePermissions` with
  `val X = create("…")` (not `const val`: only `create` declares the node). `CorePermissions.declareAll()`
  initialises every nested object at start, so nothing else needs to be listed.
- **Nodes known only at runtime** (config-defined groups, per-server nodes): call
  `CorePermissions.create(node)` (or `SurfPermissions.create`) when they are read; they reach the
  platforms the same way.
- **Platforms** (attached by the core feature of each plugin): Paper registers every node as a
  Bukkit `Permission` (`PaperPermissionRegistrar`); Velocity and Minestom check every node once
  on LuckPerms' `default` group (`LuckPermsPermissionRegistrar`), which feeds LuckPerms' registry
  of known permissions, so `/lp(v) … permission set` and the web editor suggest them.
- **Moving a surf-api `PermissionRegistry` object over** (essentials, whitelist, deathmessages,
  bitmap, …): replace `object X : PermissionRegistry()` by a nested group in `CorePermissions`,
  keep the `create(...)` calls. Do not keep both: surf-api's `create` throws when the Bukkit
  permission already exists. Plain string constants (maintenance, premium, commandcontrol) become
  `val X = create("…")` the same way. Prefixes that are not nodes themselves (e.g.
  `Vanish.VANISH_PRIORITY` for `surf.core.vanish.priority.<n>`) stay `const val`.

The old → new mapping of every command and permission node is listed in
[docs/command-migration.md](command-migration.md); LuckPerms groups on the live network must be
updated with it.
