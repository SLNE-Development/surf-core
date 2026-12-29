# Join requirements (join gates)

Who may join the network or a server is decided by **join requirements**, one small API used by
every platform (plan §3 "Join gates"). They replace the separate login listeners of
surf-maintenance and surf-whitelist, surf-core's max-player bypass and essentials' restart block.

## API (`surf-core-api-common`, `dev.slne.surf.core.api.join`)

```kotlin
fun interface JoinRequirement {
    /** null = allowed, otherwise the kick reason */
    suspend fun check(attempt: JoinAttempt): Component?
}

interface JoinAttempt {
    val uuid: UUID
    val name: String
    val server: String?                       // proxy: null = network login; else the target backend
    suspend fun hasPermission(permission: String): Boolean   // works before the player is online
}

object JoinRequirements {                     // one per server (JVM)
    fun register(id: String, requirement: JoinRequirement)
    fun unregister(id: String)
    val ids: List<String>
    suspend fun check(attempt: JoinAttempt): JoinDenial?
}
```

A player joins only if **every** registered requirement allows it; otherwise they are refused with
the reason of the first one that refuses (registration order). A requirement that throws refuses
the join with a generic "could not be checked" message and logs the exception, so a gate that
cannot be checked stays closed. Other plugins register their own requirements on the platform
they run on.

## Where they are checked

| When | Where | Requirements |
|---|---|---|
| Network login (`LoginEvent`) | proxy | the proxy's (`server = null`) |
| Every server connection, initial server and switches (`ServerPreConnectEvent`) | proxy, then the target backend over Redis | the proxy's (`server = target`), then the backend's |
| A player arrives on a backend the proxy did **not** check | the backend itself (Paper `AsyncPlayerPreLoginEvent`, Minestom first configuration) | the backend's |

- The proxy asks the backend with `BackendJoinCheck.Request` on the shared Redis connection; only
  the named backend answers. A backend that allows the player reserves a place for them for 10
  seconds: `max-players` counts players on their way as online, and the backend does not check them
  again when they arrive. The requirements of different players are checked at the same time (a
  slow LuckPerms load or Discord bot answer holds up nobody else); only the last step, counting the
  free places again and reserving one, is atomic, so two players cannot both get the last place.
  The one who comes second is refused as `max-players` (holders of `surf.core.bypassmaxplayers`
  still get in). A check that took 7 seconds or longer reserves nothing: the proxy has let the
  player through already, so the backend checks them itself on arrival.
- Only surf-core backends (known to the server registry) are asked. Every surf-core backend
  answers, also with the feature `join` off (then "allowed" at once) and when its check fails (then
  "allowed" without a reservation, so it checks the player itself on arrival). If the backend does
  not answer within 7 seconds (above the 5 s `discord-link` gives the Discord bot) the proxy lets
  the player through and the backend checks them on arrival.
- Without a proxy in front (standalone build server) nobody asks, so the backend always checks.
- A refused **switch** keeps the player on their server and shows them the reason in chat; a
  refused **initial server** disconnects them with the reason.
- A switch requested through surf-core (`SurfPlayer.send`, the queue) answers
  `SurfServerConnectResult.Status.CONNECTION_CANCELLED` with the refusing requirement's id in
  `deniedBy` and its reason in `velocityMessage`. The queue asks quietly (no chat message) and
  decides by the id: `max-players` → the queue waits; `restart`, `maintenance` → the queue waits
  until the server opens again, nobody loses their place; any other id (`whitelist`,
  `discord-link`, gates of other plugins) → the player leaves the queue and gets the reason once.

## Language of the refusal

Reasons are translation keys (`join.*`, `maintenance.*`, `discord-link.*`, see translations.md),
rendered with `JoinAttempt.language()` (core-client): the language the attempt carries
(`LocalizedJoinAttempt`), otherwise `SurfTranslations.language(uuid)`.

- Server connections through the proxy: the player is connected to the proxy, so their language is
  known (setting, then client); the proxy sends it with `BackendJoinCheck.Request.language`, and the
  backend refuses in it.
- Network login on the proxy: only the client's locale if it reported one already, otherwise German.
- A backend checking a player itself (Paper pre-login, Minestom first configuration): the player is
  not on that server yet, so German (`Languages.FALLBACK`).
- Disconnect layouts are built with `translatedDisconnectMessage(language, titleKey, reasonKey,
  footerKey)` (surf-api's layout; the title is a plain text written in capitals).
- `JoinRequirements`' own "could not be checked" message lives in api-common, which has no
  translations, and is still German only.

## Built-in requirements

| Id | Platform | Refuses | Bypass |
|---|---|---|---|
| `maintenance` | Velocity | network login during global maintenance; connections to a server in maintenance | `surf.core.maintenance.bypass` |
| `whitelist` | Paper | players not on the vanilla whitelist while it is on (operators pass, as in vanilla) | — |
| `discord-link` | Paper | players without a linked Discord account (and, if required, without membership on the Discord server) on servers where it is enabled | `surf.core.discordlink.bypass` |
| `restart` | Paper (essentials) | everyone during the last `joinBlockSeconds` (config store `essentials`/`restart`, default 30) of a `/restart` countdown and once the restart shutdown has begun | — |
| `max-players` | Paper, Minestom | players while the server is full; the vanilla/Minestom full checks always pass now | `surf.core.bypassmaxplayers` |

`/surfcore join requirements` (`/surfcorevelocity join requirements`) lists the requirements of
that server.

## Commands and permissions

| Old | New | Permission |
|---|---|---|
| `/maintenance enable [countdown]` | `/surfcorevelocity maintenance enable [countdown]` | `surf.core.admin.maintenance.enable` |
| `/maintenance disable` | `/surfcorevelocity maintenance disable` | `surf.core.admin.maintenance.disable` |
| `/maintenance status` | `/surfcorevelocity maintenance status` | `surf.core.admin.maintenance.status` |
| `/maintenance kick` | `/surfcorevelocity maintenance kick` | `surf.core.admin.maintenance.kick` |
| `/maintenance #cancel` | `/surfcorevelocity maintenance cancel` | `surf.core.admin.maintenance.cancel` |
| `/maintenance reload` | removed: MOTD and version text are in the config store (`/surfcorevelocity config set maintenance maintenanceMotd …`), which reloads on change | |
| `/maintenance server <server> enable\|disable\|status\|kick\|#cancel [countdown]` | `/surfcorevelocity maintenance server enable\|disable\|status\|kick\|cancel <server> [countdown]` | `surf.core.admin.maintenance.server` |
| `surf.maintenance.command` | the action nodes above | |
| `surf.maintenance.bypass` | `surf.core.maintenance.bypass` | |
| `/fwhitelist-toggle <true\|false>` (Discord membership check) | `/surfcore discord-link enable\|disable\|status\|reload`, `/surfcore discord-link membership <on\|off>` | `surf.core.admin.discordlink.<action>` |
| `surf.freebuild.whitelist.toggle` | the action nodes above | |
| `surf.freebuild.whitelist.bypass` | `surf.core.discordlink.bypass` | |
| `/changeslot <amount>` (essentials), `/nmaxplayers <server> <amount>` (Paper) | `/surfcore join maxplayers <amount> [server]` (default: this server) | `surf.core.admin.maxplayers` |
| — | `/surfcore join requirements`, `/surfcorevelocity join requirements` | `surf.core.admin.join.requirements` |

Minestom keeps its `/nmaxplayers` until the network commands are swept (phase C).

## Feature switches and connections

- `discord-link` (the former Paper feature `whitelist`) and `deathmessages` are **on by default**
  now. Neither opens a database or Redis connection of its own any more, so both run on the same
  server:
  - discord-link looks the link up through the microservice (`ConnectionRpcService
    .findDiscordAccountId`, table `public.account`) and asks the surf-discord bot about the
    membership with `DiscordMemberShipRequest` on the shared Redis connection.
  - deathmessages reads and writes its deaths through `DeathRpcService`; the microservice keeps
    them in `"surf-death-messages".death_deaths` (schema configurable with
    `SURF_CORE_SCHEMA_DEATHMESSAGES`).
- The **gate** `discord-link` is off on every server until enabled there
  (`/surfcore discord-link enable` writes `enabled: true` to `discord-link/config.yml` of that
  server, `membership on|off` the `membership-required` next to it; see config-store.md),
  because the old plugin was only installed on the survival servers.
- The gates themselves belong to the feature `join` (on every platform). Switched off on a server,
  nobody evaluates them there and `JoinRequirements.register`/`check` throw
  `FeatureDisabledException`; `maintenance` and `discord-link` depend on `join`
  (`FeatureDependencies`), essentials registers `restart` only when `join` runs.
- Config: maintenance's MOTD and version text are feature `maintenance` in the config store
  (`MaintenanceTexts`, server-list texts without a player, so they stay config values and are not
  translated); the maintenance **state** stays in Redis (`maintenance:global`,
  `maintenance:servers`) on surf-core's shared Redis connection (no connection of its own since
  phase C), with `maintenance/config.yml` as the proxy's local copy: written on every change (also
  changes made on other proxies) and on shutdown, it seeds Redis only when Redis lost the state
  (flush, no persistence; the marker `maintenance:initialized` tells that apart from "no server in
  maintenance"), so a network in maintenance does not open by accident.
- Countdowns are shared in Redis (`maintenance:countdowns`): `status`, `cancel` and `disable` work
  on every proxy, each proxy announces them to its own players, the first proxy to claim a due
  countdown switches maintenance on, and they survive a restart of the proxy that started them.
  `enable` without a countdown kicks like the end of a countdown. Server maintenance moves the
  players of that server to the first server of the proxy's try list that is not in maintenance;
  only who cannot be moved is disconnected. discord-link's `enabled`/`membershipRequired` are feature
  `discord-link`. The join gates have no config of their own (the player limit is the server's).

## Deployment notes

- surf-discord must know the new class names of the membership request
  (`dev.slne.surf.core.core.common.discordlink.DiscordMemberShipRequest`/`Response`); deploy its
  matching version together with surf-core, otherwise every membership check fails and players are
  refused on servers that require the membership.
- Survival servers: run `/surfcore discord-link enable` once (and `membership off` where only the
  link is required), replacing the old `plugins/surf-whitelist/config.yml`.
- The microservice needs the old surf-deathmessages schema: set `SURF_CORE_SCHEMA_DEATHMESSAGES` if
  it was not `surf-death-messages`. The `database.yml` of the old plugin is no longer read.
- LuckPerms: `surf.maintenance.*` → `surf.core.maintenance.bypass` / `surf.core.admin.maintenance.*`,
  `surf.freebuild.whitelist.*` → `surf.core.discordlink.bypass` / `surf.core.admin.discordlink.*`,
  `surf.essentials.changeslot.command` → `surf.core.admin.maxplayers`.
