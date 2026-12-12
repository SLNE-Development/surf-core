# Plan: merge surf-core into this repo and rename surf-player to surf-core

Decisions already made:

- This repo becomes **surf-core** (renamed on GitHub after the old surf-core repo is archived or
  renamed). surf-core's code comes in **with its git history**.
- **Everything is restructured**: surf-core moves into this repo's layout (`api`, `core`, `runtime`)
  and every `dev.slne.surf.player` becomes `dev.slne.surf.core`. surf-core's API is not kept
  source-compatible.
- **`SurfPlayer` becomes the community player**: `SurfCommunityPlayer` is removed, `SurfPlayer`
  implements every capability. The surf-player API no longer refers to surf-core as an external
  library.
- **One microservice** (surf-core's merges into the player microservice). The launcher stays a
  separate module.
- **surf-core's team/admin commands move** to `surf.core.team.*` / `surf.core.admin.*`, so
  `surf.core.command.*` stays player-only.

## 1. Target layout

| Directory | Artifact / plugin | Content |
|---|---|---|
| `api/common` | `surf-core-api-common` (published) | today's `surf-player-api` + surf-core `api-common` |
| `api/paper` | `surf-core-api-paper` (published) | surf-core `api-paper` (command arguments, `Player.surfPlayer`, …) |
| `api/velocity` | `surf-core-api-velocity` (published) | surf-core `api-velocity` |
| `api/minestom` | `surf-core-api-minestom` (published) | surf-core `api-minestom` |
| `core/core-common` | `surf-core-core-common` | both `core-common`s (RPC/Redis contracts, services) |
| `core/core-client` | `surf-core-core-client` | both clients; one Redis and one RabbitMQ connection |
| `runtime/paper` | plugin `surf-core-paper` | both Paper plugins |
| `runtime/minestom` | plugin `surf-core-minestom` | both Minestom plugins |
| `runtime/velocity` | plugin `surf-core-velocity` | both Velocity plugins |
| `runtime/microservice` | `surf-core-microservice` (Docker image) | both microservices |
| `runtime/placeholder-expansion` | `surf-core-placeholder-expansion` | unchanged apart from the rename |
| `runtime/launcher` (+ `launcher-api`) | `surf-core-launcher-server` | surf-core launcher, unchanged in behaviour |

Why these artifact names: the surf-api Gradle plugin (`withCorePaper()` etc.) adds
`dev.slne.surf.core:surf-core-api-<platform>:+` and the server plugins `surf-core-paper`,
`surf-core-velocity` and `surf-core-minestom`. Keeping exactly these names means **surf-api needs no
change**. Plugins that used `surf-player-api` switch to `surf-core-api-common` (or simply
`withCore…()`).

Packages: `dev.slne.surf.core.api.<feature>` (`chat`, `clan`, …, plus `player`, `server`, `event`
from surf-core), `dev.slne.surf.core.core.{common,client}.<feature>`,
`dev.slne.surf.core.{paper,minestom,velocity,microservice}.<feature>`. surf-core's classes are
sorted into features (`player`, `server`, `event`, `network` for the n* commands, `hub`,
`transfer`, `launcher`).

Version: **3.0.0** (breaking for every consumer).

## 2. Steps

1. **Import history**: `git merge --allow-unrelated-histories` of surf-core `version/26.2` into a
   temporary `import/surf-core/` directory on `version/26.3`, as its own commit.
2. **Move surf-core into the layout** above (git mv, so the history follows), merge the build
   scripts, one root `settings.gradle.kts`. Build green with the old packages first.
3. **Rename** `dev.slne.surf.player` → `dev.slne.surf.core` and every `surf-player` identifier
   (artifacts, plugin names, `SurfPlayerApi` → part of `SurfCoreApi`, Gradle project names, docs,
   Docker/test network, bot tests). surf-core's own packages are moved into the feature structure in
   the same pass.
4. **Remove the cross references and the workarounds they forced**: every
   `import dev.slne.surf.core.api.common…` in the former surf-player code becomes an in-repo
   reference; no dependency on the published surf-core any more. Places where surf-player had to
   work around surf-core being an external library are rebuilt the direct way:
   - **Clan member activity**: the clan microservice keeps a read-only copy of surf-core's
     `surf_players` table definition (`clan/db/table/SurfPlayersTable.kt`). It uses the one player
     table of the player feature instead.
   - **Name resolution**: `util/player-names.kt` chains online players → `getOfflinePlayer` →
     Mojang with its own 2-minute cache, and 13 files call `getOfflinePlayer` only to get a name.
     Replaced by `SurfPlayer.name` / the player service, Mojang stays the last fallback in one place.
   - **Vanish**: vanish plugs into surf-core from outside (`CorePlayerStatusAccess`) and wraps
     surf-core's arguments and `OfflinePlayerNameCache` in `PlayerVisibility`. Visibility becomes
     part of the core player lookup and the arguments, so nothing can bypass it;
     `CorePlayerStatusAccess` goes away.
   - **Queue transfers** call `sendPlayerAwaiting` from the outside (`QueueTransfer.kt`); the queue
     uses the internal transfer service and the `max-players` join requirement.
   - **Two connections**: every server opens surf-core's and surf-player's Redis and RabbitMQ
     connections; one of each remains.
   - **Display names**: surf-core sets the LuckPerms display name on join (Paper `onJoin`, Minestom
     `MinestomPlayerDisplayNameService`) while tab, nametag and chat set their own. One owner: the
     tab/nametag feature.
   - **Join/quit**: surf-core's `PlayerConnectionMessages`/whereami-on-join and surf-player's
     connection messages and Velocity listeners (friends notifications, playtime sessions) hang off
     the core's connect/disconnect events instead of separate platform listeners.
   Other spots found during the move are fixed the same way and listed in the PR.
5. **`SurfPlayer` = community player, a value class**: `@JvmInline value class SurfPlayer(val uuid:
   UUID)`, free to create and never cached, implementing every capability (`ChatCapability`,
   `ClanCapability`, …). surf-core's player data becomes capabilities too:
   - `PresenceCapability`: `isOnline`, `name`, `currentServer`, `currentProxy`, `connectedSince`
     (non-suspending, read from the Redis SyncMap; `null` when offline), `sendText(…)`,
     `send(server)` / `send(proxy)` and `teleportTo(target)` (suspend).
   - `HistoryCapability`: `firstSeen()`, `lastSeen()`, `nameHistory()`, `ipHistory()`,
     `textureHistory()` (suspend, via RPC).
   The mutable snapshot surf-core keeps in Redis today (`data class SurfPlayer`) is renamed to an
   internal `PlayerSession` in `core-common` and is no longer API. `SurfCommunityPlayer` and
   `SurfPlayerApi.player(uuid)` go away; `SurfCoreApi.player(uuid)`, `player(name)` (suspend,
   resolves the name), `onlinePlayers()` return `SurfPlayer`. Platform helpers stay:
   `Player.surfPlayer`, `SurfPlayer.bukkitPlayer` / `velocityPlayer` / `minestomPlayer`.
   There is no separate offline type: online and offline players are both `SurfPlayer`. The command
   arguments are merged with surf-player's vanish-aware ones into two per platform, published in
   `surf-core-api-<platform>`: `playerArgument` (online in the network, hides vanished players) and
   `offlinePlayerArgument` (any known player; a vanished one only shows up like an offline player).
   surf-core's `SurfPlayerArgument` / `SurfOfflinePlayerArgument` classes are removed.
6. **One client, one microservice**: one `RedisApi.create("surf-core")`, one
   `ClientRabbitMQApi`/`ServerRabbitMQApi` named `surf-core`. surf-core's RabbitMQ handlers become
   RPC services like the other features (`player`, `history`). Database: surf-core's tables stay in
   their schema (configurable `SURF_CORE_SCHEMA_CORE`, default `surf-core`, where they are today).
7. **Commands and permissions** (conventions doc updated, `surf.player.*` → `surf.core.*`):
   - Player: `/hub` (`/lobby`, `/l`), `/whereami` → `surf.core.command.hub|whereami`.
   - Team: `/lastseen`, `/ninfo`, `/nlist`, `/nserver`, `/ntp`, `/nsend`, `/nbroadcast` →
     `surf.core.team.<name>` (exact split confirmed with you before step 7).
   - Admin: `/surfplayer` → **`/surfcore`**, `/surfplayervelocity` → **`/surfcorevelocity`**.
     surf-core's `/surfcore reload|clearinternalplayercache|testawaitingsend`, `/nmaxplayers` and
     Velocity `/core player|service|togglecoreservicestatusmessages` become
     `/surfcore core …` / `/surfcorevelocity core …` with `surf.core.admin.core.<action>`.
   - Unchanged meaning, renamed only where they collide: `surf.core.bypassmaxplayers`,
     `surf.core.whereamijoin`, `surf.core.servernotify`, `surf.core.server.<name>`,
     `surf.core.bypass`, `surf.core.team` (Velocity domain) → the last one becomes
     `surf.core.team.domain` because `surf.core.team` is now the team prefix.
8. **Infrastructure names**: Redis keys `surf-core:<feature>:<name>` (surf-core's
   `surf-core:surf-players` → `surf-core:player:players`, …), one queue `surf-core`, config folders
   `plugins/surf-core-paper/<feature>/`, surf-core's `config.yml` (server name) stays in the root of
   the plugin folder. Docker image `ghcr.io/slne-development/surf-core-microservice`.
9. **CI**: one publish workflow (surf-core's: release jars + microservice image), publishing only the
   four `surf-core-api-*` artifacts and the jars.
10. **Verification**: unit tests, a manual check on the test network, a prod-copy start of the merged microservice
    (local only, as before).
11. **Docs**: conventions, command/permission migration (surf-player → surf-core and surf-core old →
    new), deployment checklist, API changes; LuckPerms script extended.

## 3. Seven more repos

surf-essentials, surf-maintenance, surf-premium, surf-commandcontrol, surf-whitelist,
surf-bitmap-provider and surf-deathmessages come in like surf-core: **with their git history**,
moved into the layout, packages `dev.slne.surf.core.*`, permissions `surf.core.*`.

| Repo | Becomes feature | Platforms | Notes |
|---|---|---|---|
| surf-essentials | `essentials` | Paper | ~60 commands incl. vanilla overrides (gamemode, tp, give, whitelist, stop, …), kept |
| surf-maintenance | gate `maintenance` of `join` | Velocity | `/surfcorevelocity maintenance enable|disable|status|kick [server] [countdown]`; Redis state as today; MOTD and version text (today hard-coded "1.21.10") into the database config |
| surf-whitelist | gate `discord-link` of `join` | Paper | link lookup via RPC, reusing the connection feature's `public.account` repository; the Discord membership request to the bot changes package → PR in **surf-discord** |
| surf-premium | `premium` | Velocity | `/premium`, Tebex notice; shop URL into the database config |
| surf-commandcontrol | `commandcontrol` | Paper, Minestom | groups and command lists move into the **database**; every server reloads them when they are edited (Redis event); **per-server allow-lists** (e.g. open `/warp` on the event server only) on top of the network-wide groups; edited with `/surfcore commandcontrol list|set|add|remove|delete|reload … [--server|--category|--global]` (done: own table `command_control_groups`, docs/commandcontrol.md; Minestom still open) |
| surf-bitmap-provider | `bitmap` (API in `surf-core-api-common`, `dev.slne.surf.core.api.bitmap`) | all | `/lettergen` → `/surfcore bitmap translate|head`; its MiniPlaceholders expansion joins `surf-core-placeholder-expansion`; `surf-bitmap-provider-common` is no longer published |
| surf-deathmessages | `deathmessages` | Paper | table `death_deaths` stays in schema `surf-death-messages` (`SURF_CORE_SCHEMA_DEATHMESSAGES`); reads and writes go through RPC; `/death` |
| surf-transaction (added after the seven) | `transaction` (API in `surf-core-api-common`, `dev.slne.surf.core.api.transaction`) | Paper, Velocity, Minestom; microservice | the separate transaction microservice becomes RPC services (`TransactionRpcService`, `AccountRpcService`, `CurrencyRpcService`) in `surf-core-microservice`; tables stay in schema `surf-transaction` (`SURF_CORE_SCHEMA_TRANSACTION`); `/balance`, `/pay`; `/transaction` and `/currency` → `/surfcore transaction add|remove|deposit|currency …|reload`; PlaceholderAPI identifier `surf-transaction` kept; config `transaction` in the database (pay bounds, notification sound); see [imported/surf-transaction.md](imported/surf-transaction.md) |

### surf-essentials parity with vanilla 26.3

surf-essentials is old and replaces many vanilla commands with outdated trees. Every command was
compared with the 26.3 Brigadier tree from the data generator; the full result is in
[essentials-vanilla-parity.md](essentials-vanilla-parity.md). In short:

- 13 real bugs are fixed (e.g. `/function` always throws, `/advancement` only reaches the first
  player, `/xp set` does nothing, `/spectate` with two arguments is reversed, `trough` instead of
  `through`).
- **No command is removed.** Every override keeps its own messages and additions and is **fixed**
  to the vanilla 26.3 tree: vanilla argument types (entity selectors, `game_profile`,
  `minecraft:time`, block positions, literals), every branch vanilla has (e.g. `tp … facing`,
  `time pause|resume|rate`, `whitelist add|remove|reload`), every source allowed where vanilla
  allows it (console, command blocks, `execute as … run`). Aliases that shadow vanilla commands
  (`enchant`, `damage`) stay too, but then follow the vanilla tree for those names. The stub
  `attribute` is implemented after the vanilla tree instead of deleted.
- `/sendranks` is removed (fake tab entries outside the tab feature).
- essentials also runs on **Minestom**: the commands that make sense without vanilla world
  mechanics (gamemode, fly, speed, heal, god, tp, hat, broadcast, list, info, effect, kill, time,
  weather, …) get a Minestom implementation sharing the command tree and messages; the list comes
  with the permission table for approval.
- Own commands get proper argument types (async offline players instead of blocking name lookups,
  many targets where bulk actions make sense, bounds on numbers).

### Overlaps essentials ↔ surf-core: one command, network-wide

One command each, network-wide by default, local where it makes sense. The `n*` names disappear:

| Today | Becomes |
|---|---|
| `/broadcast`, `/nbroadcast` | `/broadcast chat|actionbar|title … [--server <server>]` (default: whole network) |
| `/list`, `/nlist` | `/list [server]` (network overview; with a server: its players) |
| `/pinfo`, `/ninfo player|server` | `/info player <player>`, `/info server <server>` |
| `/tp`, `/teleportoffline`, `/ntp` | `/tp <player>` reaches players on other servers (sends you there first); offline target stays `/tpoffline` |
| `/changeslot`, `/nmaxplayers` | `/maxplayers [server] <amount>` |
| `/nserver`, `/nsend` | `/server <server>`, `/send player|server|all|current …` |

### Join gates

A small API every platform uses for "may this player join":

```kotlin
fun interface JoinRequirement {
    /** null = allowed, otherwise the kick reason */
    suspend fun check(player: JoinAttempt): Component?
}

object JoinRequirements {   // per platform, in surf-core-api
    fun register(id: String, requirement: JoinRequirement)
    fun unregister(id: String)
}
```

The player joins only if **every** registered requirement allows it; otherwise they are kicked with
the reason of the first one that refuses. `JoinAttempt` carries uuid, name and the target server
(proxy: network login or server switch; backend: the local server). Built in: `maintenance`
(Velocity, global and per server), `discord-link` (Paper, the former surf-whitelist), `whitelist`
(Paper, vanilla), `restart` (Paper, during a `/restart` countdown), `max-players` (the existing
bypass). Other plugins can register their own. Shared `duration` argument and countdown broadcaster
for maintenance and restart.

### Permissions of the new features

Everything a player uses, including former premium perks such as `/workbench`, `/anvil`, `/hat`,
goes under `surf.core.command.*`. Because of that the default group **no longer gets the wildcard**
`surf.core.command.*`; the LuckPerms script grants it an explicit list, and premium gets its perk
commands. Staff tools go to `surf.core.team.*`, server and world administration to
`surf.core.admin.*`.

### Where team and admin commands live

Top level keeps only (1) player commands, (2) commands with vanilla names, because they replace the
vanilla command (`/gamemode`/`/gm`, `/tp`, `/give`, `/kill`, `/effect`, `/time`, `/weather`,
`/gamerule`, `/summon`, `/clear`, `/enchant`, `/xp`, `/spectate`, `/whitelist`, `/list`, `/stop`,
`/reload`, …; moving them would expose the vanilla original to datapacks and command blocks), and
(3) these shortcuts for staff tools used constantly in game:

| Shortcut | Long form |
|---|---|
| `/tc`, `/teamchat` | `/surfcore chat teamchat` |
| `/vanish`, `/v` | `/surfcore vanish toggle` |
| `/fly` | `/surfcore essentials fly` |
| `/heal` | `/surfcore essentials heal` |
| `/restart` | `/surfcore essentials restart` |

Everything else that is team or admin goes below `/surfcore <feature> …` (`/surfcorevelocity` on
the proxy): `/surfcore chat spy|slowchat|broadcast`, `/surfcore network
list|info|send|server|maxplayers|lastseen` (the former `n*` commands and their essentials
counterparts; `/tp` stays top level and is network-wide), `/surfcore essentials
god|speed|tpr|top|tpoffline|gmoffline|skin|hurt|strike|itemedit|tool|spawner|world|serializeitem|testsound`,
`/surfcorevelocity maintenance …`, `/surfcorevelocity core player|service …`. Permission nodes do
not change with the path. `docs/command-conventions.md` is updated accordingly (team commands no
longer have their own roots apart from the shortcuts).

**Amended in 3.3:** nobody typed the long forms, so every `/surfcore essentials` action is a
top-level command again under its former surf-essentials label and aliases (plus its action name),
and the `/surfcore network` actions are `/nlist`, `/ninfo`, `/nsend`, `/nserver`, `/nmaxplayers`,
`/lastseen`, `/nbroadcast`, `/ntp` again; each needs only its own node, the long forms stay. See
`docs/command-migration.md`, "Essentials commands" and "Network and core commands".

## 4. Build server without proxy (standalone mode)

`config.yml` of `surf-core-paper` gets `standalone: false`. With `true` the Paper server creates the
`SurfPlayer` itself on join (and removes it on quit) instead of waiting for Velocity, so a server
without a proxy in front works. Network features that need the proxy (server switch, transfer,
`/send`) answer with a clear message instead of failing.

## 5. Command arguments in English

All argument names and literal values become English across the project: `<spieler>` →
`<player>`, `[seite]` → `[page]`, `an|aus` → `on|off`, `<einstellung>` → `<setting>`, `<farbe>` →
`<color>`, `<mitglied>` → `<member>`, `<nachricht>` → `<message>`, `<ziel>` → `<target>`, `<von>`
/`<bis>` → `<from>`/`<to>`, etc. No German aliases. Messages and descriptions stay German.

## 6. Switching features off per server

`features.yml` in the root of each plugin folder (`plugins/surf-core-paper/features.yml`, …) lists
every feature the platform hosts with `true` (default) or `false`. A disabled feature loads
nothing on that server: no commands, listeners, tasks, packet handlers or config files. Its API
**fails hard** there: every call throws `FeatureDisabledException("tab is disabled on lobby01")`,
so a plugin that relies on a disabled feature notices at once instead of silently getting wrong
values. Features that need another feature (e.g. nametag needs tab, profile needs friends/clan)
refuse to start with a clear log line if their dependency is off. The microservice always hosts
every feature. `/surfcore` only lists the features enabled on this server.

## 7. Translations

Built after crownfall's `core/i18n` (`S:\Workspaces\crownfall\server\core\i18n`): `TranslationBundle`
(language → key → parsed text, lock-free reads), `Translator` (requested language, then fallback
`de`, then the key itself), ICU-style texts with `{name}` placeholders, `{n, plural, one {...}
other {...}}`, styled spans and `<prefix/>`, ICU4J for plural rules and number formats. Its tests
come along.

- **Source**: a table `translations` (language, key, text, updated_at) in a `surf-core` schema,
  owned by the microservice. Every feature ships its German and English texts in the jar
  (`i18n/<feature>/de.yml`, `en.yml`); on start the microservice inserts keys that are missing and
  never overwrites edited texts. Clients load the bundle over RPC at start and replace it when the
  microservice announces a change (Redis event). `/surfcore i18n reload` and
  `/surfcore i18n set <language> <key> <text>` for live edits.
- **Language of a player**: the client language (`de_*` → `de`, everything else → `en`), overridden
  by the setting `language:override` (`auto`, `de`, `en`) in `/settings`.
- **Migration**: every player-facing text of every feature (including the seven repos) becomes a
  key `<feature>.<area>.<name>`; German is taken over verbatim, English is written new. A unit test
  fails if a key exists in only one language or a placeholder differs between them. Console/log
  texts stay English and untranslated.

## 8. One permission registry for all platforms

Today permission nodes live in many places, and **all of them are merged into the new registry**
(their constants move over, the old objects are deleted):

- surf-player: `ChatPermissions`, `ClanPermissions`, `ConnectionPermissions`,
  `ContentCreatorPermissions`, `FriendPermissions`, `JourneyMapPermissions`,
  `MinimapPermissions`, `NametagPermissions`, `PlaytimePermissions`, `ProfilePermissions`,
  `QueuePermissions`, `SettingsPermissions`, `TabPermissions`, `VanishPermissions` and the admin
  root in `AdminCommandHelp`;
- surf-core: `CorePermissions`, the Paper `PermissionRegistry` (surf-api's) and the Velocity
  `PermissionList`;
- the seven repos: essentials' `EssentialsPermissionRegistry`, the `PermissionRegistry` objects of
  whitelist, deathmessages and bitmap-provider, and the string constants of maintenance, premium
  and commandcontrol (including commandcontrol's config-defined group permissions, registered at
  runtime through the same registry).

The result is **one registry in `core-common`**, used by every feature on every platform:

```kotlin
interface SurfPermissionRegistry {
    /** Declares [node] and returns it, like surf-api's PermissionRegistry.create. */
    fun create(node: String): String
    val nodes: Set<String>
}

object CorePermissions : SurfPermissionRegistry by permissionRegistry() {
    // grouped per feature, e.g.
    val CHAT_TEAMCHAT = create("surf.core.team.teamchat")
}
```

Each platform plugs in an implementation that makes the nodes known where it can:

- **Paper**: registers each node as a Bukkit `Permission` (as surf-api's registry does today), so
  LuckPerms suggests it.
- **Minestom**: keeps the set for LuckPerms' Minestom integration and `/surfcore` listings.
- **Velocity**: has no registration API. Once LuckPerms is loaded, every declared node is checked
  once through the public LuckPerms API (on the default group, result discarded). Every check feeds
  LuckPerms' internal registry of known nodes, so tab completion and the web editor suggest them.
  Before building this I verify in the LuckPerms source that a group check really reaches that
  registry; the fallback is reflection on it.

The node strings themselves are what section 2, step 7 and section 3 decide.

## 9. Configuration in the database (proposal)

Goal: set things once for the network instead of on every server. One config store owned by the
microservice:

- Table `config_entries` (feature, scope, key, value as JSON, updated_at, updated_by). `scope` is
  `global`, `category:<name>` (e.g. all lobbies) or `server:<name>`; the most specific scope wins.
- Every feature declares its config as today (a data class with defaults); the defaults are seeded
  on first start, never overwriting edited values.
- Clients load their features' config over RPC at start and reload when the microservice announces a
  change (Redis event), like translations. Each server keeps the last loaded copy in
  `plugins/surf-core-*/cache/config.json` and starts from it when the microservice is unreachable.
- Editing: `/surfcore config get|set|reset <feature> <path> [value] [--server <s>|--category <c>]`,
  `export`/`import` of a feature as YAML for bigger edits.

What stays a local file: what a server needs before it can reach the microservice or to know who it
is: database/Redis/RabbitMQ connection, server name/category/uuid (`config.yml`), `standalone`, the
launcher config. Secrets (Discord bot token, Twitch credentials, OpenAI key) move to environment
variables of the microservice, not into the database.

| Today | Proposal |
|---|---|
| `features.yml` (per server) | database, scope `server:` / `category:` (the cache file covers start without microservice) |
| tab: header, footer, formats, update interval | database, global with per-server/category overrides |
| nametag format | database |
| chat: format, MOTD, spam and auto-disable thresholds, connection messages, AI moderation settings (not the key), Discord webhook URLs | database |
| clan: limits, tag rules, colours | database |
| playtime: AFK threshold, categories, flush interval | database |
| queue: per-server queue settings, priorities, reconnect (Velocity) | database, scope `server:` |
| content creator: Twitch channel list, live check interval | database (the creator list as its own table) |
| minimap: per-server mod rules (radar, cave mode, waypoints) | database, scope `server:` |
| vanish: settings | database |
| connection (Velocity): link texts, providers | database; bot token → env |
| maintenance: MOTD, version text, servers in maintenance | database (state stays mirrored in Redis for the login check) |
| commandcontrol: groups, per-server allow-lists | database (decided) |
| premium: shop URL, group names | database |
| discord-link (whitelist): on/off per server, texts | database, scope `server:` |
| essentials: restart countdown steps, unknown-command message, spawn handling | database |
| surf-core: hub category, team domain, blocked domains | database |
| translations | database (decided) |

## 10. Error reporting

What surf-core has today: an error **code** for the player in four login/connection failures
(Velocity login timeout, kicked while connecting, stale session; backend could not verify the
player state). Findings:

- Nothing else is captured: exceptions in commands, listeners, tasks, coroutines, RPC handlers or the
  microservice only end up in the log of the server they happened on. No coroutine scope has an
  exception handler.
- `saveError` sends the code over RabbitMQ fire-and-forget. The most common case ("rabbit or
  microservice down") is exactly when this fails, so the player gets a code that never reaches the
  database.
- There is no way for staff to look a code up in game; the table is named `surf_player_errros`
  (typo).

**Decision (supersedes the list below where they differ): storage, grouping, alerting and the UI
are left to GlitchTip/Sentry.** surf-core only captures and enriches:

- Sentry Java SDK in core-client and the microservice; DSN from `SURF_CORE_SENTRY_DSN` (GlitchTip
  speaks the Sentry protocol). Without a DSN, errors are only logged.
- Capture hooks as in point 1 below (appender, uncaught handler, coroutine handlers, command,
  listener and RPC wrappers), tags as in point 2 (server, category, feature, causing plugin,
  player uuid/name, platform, version), release = surf-core version.
- **Server-wide, not only surf-core**: the hooks are installed globally, so errors of every plugin
  on the server are captured, also of plugins that know nothing about surf-core: a Log4j2 appender
  on the root logger (Paper and Velocity log "Could not pass event", scheduler and command
  exceptions there; Minestom: the server's logging backend), `Thread.setDefaultUncaughtExceptionHandler`
  (chained to any existing handler), plus surf-core's own wrappers for richer context. The causing
  plugin is found from the stack (first frame whose class loader belongs to a plugin), so an event in
  GlitchTip is tagged with the plugin that threw, not with surf-core. A bot/integration test throws
  from a separate dummy plugin and checks the event is captured and attributed to it.
- The SDK's disk cache (`cacheDirPath` in the plugin folder) keeps events while GlitchTip is
  unreachable and sends them later.
- The code shown to players is the first 8 characters of the Sentry event id, so staff search for it
  in GlitchTip. The four connection failures of surf-core report through the same path.
- No `error_groups`/`error_events` tables and no `/surfcore errors` command; the old
  `surf_player_errros` table is left untouched (dropped manually after the cutover, listed in the
  deployment checklist).

Original proposal, kept for the capture details:

1. **Capture everything**: one `ErrorReporter` in core-client and the microservice, fed by a log
   appender (ERROR level and above with a throwable), the thread uncaught-exception handler, a
   `CoroutineExceptionHandler` installed in every feature scope, and a wrapper around every command
   executor, listener registration and RPC handler. An unexpected exception in a command answers the
   player with "Interner Fehler, Code ABCD1234" instead of CommandAPI's generic text. The capture
   techniques are taken from the (abandoned) tickscope JVM code, which did this better than the
   archived surf-sentry: `S:\Workspaces\tickscope\jvm\tk-platform\tk-platform-api\...\capture\`
   (`TickscopeAppender`, `UncaughtHandler`) and `jvm/tk-agent` (`AgentUncaughtHandler`).
2. **Attribution and grouping**: every event records the plugin that caused it (first stack frame
   whose class belongs to a plugin's class loader, as tickscope did), the surf-core feature, server,
   player (if any), thread, and a fingerprint (exception type + normalised top frames of the
   causing code) so repeats are grouped instead of stored a thousand times.
3. **Storage**: tables `error_groups` (fingerprint, first/last seen, count, plugin, feature,
   sample) and `error_events` (group, code, server, player, time, message, stack) owned by the
   microservice, with a retention job. The old `surf_player_errros` rows are migrated into it.
4. **Codes survive outages**: a report is written to a local outbox (file in the plugin folder)
   first and sent by a retrying task, so codes from "microservice down" arrive once it is back.
5. **Optional Sentry**: if `SURF_CORE_SENTRY_DSN` is set (per server or microservice), every event is
   also sent to that Sentry project with the code, feature, server and plugin as tags. Without it,
   nothing leaves the network.
6. **Lookup and alerts**: `/surfcore errors code <code>`, `/surfcore errors player <player>`,
   `/surfcore errors recent [feature]` (team/admin), showing server, time, plugin, feature, message
   and the first stack frames; a new error group notifies holders of `surf.core.notify.errors` in
   game.

## 11. Change notifications for config, translations and other editable data

Everything editable outside the game (config entries, translations, commandcontrol groups and
allow-lists, feature switches, maintenance state) gets a **documented, language-neutral Redis
contract**, so a future web interface can change the database and tell every server:

- Plain Redis pub/sub channel `surf-core:changes` with a small JSON payload, not a surf-redis
  event class (those are bound to Kotlin class names and cannot be sent from a web app):
  `{"type":"config","feature":"tab","scope":"server:lobby01"}`,
  `{"type":"translation","language":"de","keys":["chat.msg.sent"]}`,
  `{"type":"commandcontrol"}`, `{"type":"features","scope":"category:lobby"}`.
- The microservice publishes the same messages after in-game edits, so there is one code path.
- Every server reloads exactly the affected part. The contract is written down in
  `docs/change-events.md` with the JSON schema of each message.

## 12. Execution

- All work happens on branch **`feat/surf-core`** (not `version/*`: a push there would publish
  3.0.0 and every consumer with `withCore…()` would pull it at once). Merged into `version/26.3`
  only when everything is green and the consumer PRs are ready.
- **Phase A, foundation (one session, sequential)**: import the eight histories, layout, rename
  to `dev.slne.surf.core` / `surf-core-*`, one Gradle build, green build and tests. Nothing else
  starts in this repo until it is merged into `feat/surf-core`.
- **Phase B, infrastructure (parallel sessions, new code)**: permission registry; config store +
  change events; translation system; error reporter; feature switches + standalone mode; join
  requirements; `SurfPlayer` value class + capabilities; microservice merge.
- **Phase C, per-feature sweeps (parallel sessions, split by feature directories)**: each session
  owns a set of features and moves them onto the infrastructure (texts → keys de+en, English
  arguments, permissions into the registry, config into the store, workarounds removed), plus the
  essentials parity fixes and its Minestom port.
- **Phase D**: prod-copy start, docs, LuckPerms script, then the
  consumer PRs (on your go) and the surf-discord PR.
- Sessions work in their own worktrees and open PRs into `feat/surf-core`; this session reviews and
  merges them.

## 13. Consequences you need to know

- **Hard cutover again.** Redis/RabbitMQ messages are identified by class name and the packages
  change, so old and new nodes cannot talk to each other. Every server runs either old or new.
- **Every plugin that uses surf-core breaks** on its next build: the Gradle plugin pulls
  `surf-core-api-*:+`, so it gets 3.0.0 automatically. Known users from a code search (incomplete):
  civilization, surf-stats, surf-lobby, surf-event, surf-skills, surf-ban-bypass,
  surf-transaction, surf-seasonal-events, surf-punish, surf-parkour, surf-jumppad, surf-anticheat,
  plus every plugin using `withCore…()`. Before publishing 3.0.0 I clone all org repos and list
  every user; then migration PRs as last time (on your go).
- **LuckPerms**: second permission migration (`surf.player.*` → `surf.core.*`, the moved surf-core
  nodes and the nodes of the seven repos, default group gets an explicit command list); the script
  gets extended.
- **The seven repos** are archived after the cutover; their jars (`surf-essentials`,
  `surf-maintenance-velocity`, …) are removed from the servers.
- **Redis flush** and deletion of the old `surf-player` queue at cutover; the surf-core database
  tables are reused as they are.
- **GitHub**: you rename/archive the old surf-core repo and rename this repo; release tags of the
  old surf-core (`v2.x`) stay in the archived repo, this repo continues with `v3.0.0`.

## 14. Monitoring: logs in Loki, metrics in Prometheus, dashboards in Grafana

Modelled on crownclash (`infra/coolify/stacks/monitoring`, `infra/coolify/monitoring/**`): one
monitoring stack (Prometheus, Loki, Grafana, Alertmanager, Alloy) as a compose project with its
configuration in the repository; Grafana provisions data sources and dashboards from files.
Two differences, because the game servers are JVMs that surf-core runs inside of:

- **Logs are pushed by surf-core itself**, not only read from container output. crownclash's
  Alloy reads `docker.sock` and labels by container name; on Pterodactyl (or any host) the
  container name says nothing about the surf-core server. surf-core already installs a root
  Log4j2 appender for error reporting (§10); a second, batched and asynchronous appender pushes
  every log line of the process (all plugins and the server itself) to Loki.
- **Metric targets come from surf-core's own server registry** (Prometheus `http_sd_configs`
  against the microservice), so a new server shows up in Grafana without editing a target list.

### Logs

- Feature `monitoring` (switchable per server, §6). Log shipping is on when `SURF_CORE_LOKI_URL`
  is set; optional `SURF_CORE_LOKI_USER` / `SURF_CORE_LOKI_PASSWORD` (basic auth for a Loki behind
  a proxy). Secrets only from the environment, never from the config store.
- Paper, Velocity, Minestom and the microservice push. Stream labels (low cardinality only):
  `network` (config, default `surf`), `platform` (`paper`, `velocity`, `minestom`,
  `microservice`), `server` (surf-core server name), `category`, `level`.
  Structured metadata (searchable, not labels): `logger`, `thread`, `plugin` (the attribution of
  §10 for lines with a throwable), `error_code` (the 8-character code of §10, so a player's report
  leads straight to the log line), `player` (uuid, where a line is about one player).
- Batching by size and time, a bounded in-memory buffer that drops the oldest lines while Loki is
  unreachable (counted in a metric, never blocking a server thread), the same reentrancy guard as
  the error appender. Library: loki4j's Log4j2 appender if it shades cleanly, otherwise a small
  own appender on the Loki push API (JSON, gzip).
- Alloy (as in crownclash) only for the infrastructure containers of the monitoring host
  (Postgres, Redis, RabbitMQ, the monitoring stack itself).
- Retention 30 days (crownclash `loki.yml`).

### Metrics

- Each platform plugin and the microservice serve `GET /metrics` (Prometheus text format) on
  `SURF_CORE_METRICS_PORT` (off when unset), protected by `SURF_CORE_METRICS_TOKEN` (bearer, as in
  crownclash). Implementation: Micrometer with the Prometheus registry (or the Prometheus Java
  client), shaded into core-common; one registry per process; common tags `network`, `platform`,
  `server`, `category`.
- Service discovery: a server announces its `metricsAddress` (`SURF_CORE_METRICS_ADDRESS`,
  defaulting to its own host and the metrics port) in its registry entry; the microservice serves
  `GET /monitoring/targets` in Prometheus HTTP SD format (one target group per server with its
  labels). Prometheus scrapes the microservice statically and every server through it.
- Metric families (prefix `surf_core_`):
  - **Players**: online per server and proxy (gauge), network total (microservice, from the
    sessions in Redis), joins and quits, join denials by `JoinRequirement` id, unique players per
    day (microservice, from the player records).
  - **Server performance**: Paper TPS (1m), MSPT average and p95, loaded chunks and entities per
    world; Minestom tick time; Velocity players per backend.
  - **JVM**: memory, GC, threads, CPU, uptime (standard binders).
  - **surf-core internals**: RPC calls, latency and failures by service and method (client and
    microservice side); change-bus events by type; config and translation reloads; feature
    enabled state; captured errors by plugin (§10); dropped log lines.
  - **Features**: queue length, transfers and transfer results per queue (replaces the console
    output of `QueueMetricsLogger`); chat messages, moderated and blocked messages; friend and clan
    actions; vanished players; essentials command usage by command.
  - **Microservice**: DB pool (Hikari), RPC handler latency, Redis and RabbitMQ connection state.

### Grafana, dashboards and alerts in the repository

- `infra/monitoring/compose.yml`: Prometheus, Loki, Alertmanager, Grafana, Alloy, configured from
  `infra/monitoring/{prometheus,loki,alertmanager,alloy}/…` and
  `infra/monitoring/grafana/{provisioning,dashboards}/…`, bind-mounted read-only, same images and
  conventions as crownclash. `.env.example` lists every variable; no secret in the repository.
- Default dashboards (folder "surf-core", `allowUiUpdates: false`, edited as JSON in the repo):
  1. **Network**: players online over time (stacked by server), joins and denials, servers up,
     errors per minute, microservice and RPC health.
  2. **Server** (variable `server`, multi-select): players, TPS/MSPT, chunks and entities, JVM,
     errors, and a Loki log panel for that server.
  3. **Proxy** (variable `proxy`): players per backend, logins and denials, transfers.
  4. **Queue**: length and wait per queue, transfer rate and results.
  5. **Microservice and RPC**: calls, p95 latency and failures by method, DB pool, change bus.
  6. **Logs and errors**: log volume by level and server, error lines with `plugin` and
     `error_code`, search by player uuid or error code.
- Alerts (Prometheus rules → Alertmanager → Discord webhook `ALERTMANAGER_DISCORD_WEBHOOK_URL`):
  server target down for 2 minutes, microservice down, TPS below 15 for 5 minutes, error-rate
  spike, queue stuck (length > 0 and no transfers for 5 minutes), log shipping dropping lines.
- Test network: `docker/test-network/compose.monitoring.yml` as an optional overlay (Prometheus,
  Loki and Grafana only, with memory limits) to check the dashboards locally; off by default
  because of the 16 GB Docker VM.
- `docs/monitoring.md`: setup, variables, how to add a metric and a panel.

### Other plugins' dashboards (scope addition)

Other plugins on surf-core servers, for example a separate fingerprinting plugin, build Grafana
dashboards from their own events:

- Every pushed log line carries `plugin` as structured metadata, not only lines with a throwable.
  It comes from the logger name (the plugin's own logger, or the class loader of the class a
  logger is named after). Log4j2 ThreadContext/MDC entries become structured metadata too, so a
  plugin logs `fingerprint.result=success` without new labels.
- Public API `dev.slne.surf.monitoring.api.SurfMonitoring`, reached through surf-core-api-common:
  - `plugin(name)` returns a handle with `counter`, `timer`, `gauge` and `event(name, fields)`.
    An event is an INFO line with its fields as metadata.
  - Metrics are named `surf_<plugin>_…` and carry the common tags plus `plugin`.
  - Every call is a no-op while monitoring is off and never throws, because the callers are
    third-party plugins.
- docs/monitoring.md, "Using it from your plugin", has a fingerprint example with PromQL and
  LogQL queries and a dashboard snippet.

### Where the code lives

The generic part is one self-contained module, `monitoring/` (`surf-core-monitoring`, packages
`dev.slne.surf.monitoring.*`): the Loki appender, Sentry capture with plugin attribution, the
metrics registry with `/metrics`, and the public API. It has no surf-core dependency. surf-core
implements its SPI (`MonitoringHost`, `SurfErrorReporter.Setup`) in
`dev.slne.surf.core.core.common.monitoring.CoreMonitoring`. The module is meant to move to
surf-api unchanged. A Gradle plugin and a setup for standalone services (e.g. surf-transaction)
were considered and dropped: other services get no access for now.

Implemented by its own session in parallel to phase C (the monitoring module and
`dev.slne.surf.core.core.common.monitoring` plus small hooks in the features; hooks in files a
phase C session owns were added after that session was merged).
