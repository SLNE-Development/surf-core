# Consumers of surf-core 3.0.0

Every repository of the SLNE-Development organisation that uses the surf-core 2.x API
(`dev.slne.surf.core.api.common.*`) or the surf-player 1.x API (`dev.slne.surf.player:surf-player-api`,
`dev.slne.surf.player.api.*`), and the migration PR for each. surf-core 3.0.0 is not compatible with
either (see [command-migration.md](command-migration.md), "API changes for dependent plugins").

**Why every consumer needs a PR before the release:** surf-api's `withCoreCommon()` /
`withCorePaper()` / `withCoreVelocity()` / `withCoreMinestom()` add
`dev.slne.surf.core:surf-core-api-<platform>:+`, so each of these builds picks 3.0.0 on its next
build after 3.0.0 is published and fails to compile.

## How the PRs are built

- Branch `feat/surf-core-3` in each repo, PR into its default branch. **Merge only after surf-core
  3.0.0 is published**: until then the branches only build with this repo's `feat/surf-core`
  published to mavenLocal (`./gradlew publishToMavenLocal`, then the consumer with an init script
  that adds `mavenLocal()` for group `dev.slne.surf.core`; the init script is not committed).
- Every PR pins the API: a resolution rule in the root `build.gradle.kts` forces
  `dev.slne.surf.core:surf-core-api-*` to `3.0.0`, so the `+` of `withCore…()` cannot pick another
  major later. Explicit coordinates (`surf-core-api-paper:2.5.6`, `surf-core-api-common:+`) are set
  to `3.0.0`.
- `surf-player-api` dependencies and `surf-player-paper|minestom|velocity` plugin dependencies are
  removed: everything is in `surf-core-<platform>`, which `withCore…()` already registers as a
  required dependency. `isPluginEnabled("surf-player-paper")` checks now ask for `surf-core-paper`.

## Survey

Searched: all 95 repos of the organisation (`gh repo list SLNE-Development --limit 500`; 2 archived:
FontShield, surf-nats), default branch of each, for `withCore…()`, `surf-core-api`, `surf-player-api`,
imports of `dev.slne.surf.core.` / `dev.slne.surf.player.` and of the 14 pre-1.x plugin APIs,
`surf-core-*` / `surf-player-*` plugin names, `surf.player.*` / `surf.core.*` permission nodes,
the old surf-core / surf-player commands, and classes copied into `dev.slne.surf.core` /
`dev.slne.surf.player` packages (Redis/RabbitMQ wire classes).

Not consumers (skipped): this repo (surf-player), the old surf-core repo and the seven merged plugin
repos (surf-essentials, surf-maintenance, surf-premium, surf-commandcontrol, surf-whitelist,
surf-bitmap-provider, surf-deathmessages) are archived after the merge.

## Consumers

Effort: **S** = imports / argument renames only, **M** = API changes in a few places, **L** = many
call sites or behaviour to re-check.

| Repo | Default branch | What it uses | Effort | PR | Status |
|---|---|---|---|---|---|
| civilization | `master` | surf-core 2.x (`SurfCoreApi`, servers, `sendPlayerAwaiting`, `getPlayer`, offline-player argument, Paper `surfPlayer`) on Paper and Minestom; surf-player-api chat (pre-processor, deletion/teleport handlers), tab (render event, placeholders), queue (slots provider), clan; plugin deps `surf-player-paper/minestom`; nodes `surf.player.chat.delete/teleport` | L | [civilization#51](https://github.com/SLNE-Development/civilization/pull/51) | builds, except `civilization-minestom-lobby`, which fails on `master` too (the lobby API `dev.slne.minestom.lobby.api` is not on its classpath); needs follow-up there |
| surf-sharding | `master` | surf-core 2.x servers, connect results, `sendPlayerAwaiting`, Paper `surfPlayer`; surf-player-api chat (redirector, pre-processor, `MessageContextRenderer`) and settings; `/ntp` via `performCommand` | L | [surf-sharding#8](https://github.com/SLNE-Development/surf-sharding/pull/8) | builds, tests pass; `/ntp` → `SurfPlayer.teleportTo`, needs 3.0.0 **including [surf-player#24](https://github.com/SLNE-Development/surf-player/pull/24)** |
| surf-lobby | `version/26.2` | surf-core 2.x servers and server states, `getPlayer`, `sendPlayerAwaiting`; surf-player-api profile, settings, queue, friends; plugin deps `surf-player-paper/minestom` | M | [surf-lobby#53](https://github.com/SLNE-Development/surf-lobby/pull/53) | builds |
| surf-event | `version/26.1` | `withCore…()` in buildSrc conventions; xp-event `SurfCoreApi`; hide-and-seek surf-player-api nametag; plugin dep `surf-player-paper` | S | [surf-event#28](https://github.com/SLNE-Development/surf-event/pull/28) | builds (all 15 projects) |
| surf-odyssey | `master` | surf-core 2.x in hub-common (travel, reconnect, progression) and the Velocity runtime; surf-core-paper/velocity plugin names and docker configs (unchanged in 3.0) | M | [surf-odyssey#10](https://github.com/SLNE-Development/surf-odyssey/pull/10) | migration compiles; build fails on an unrelated Paper API change (`PlayerTakeLecternBookEvent.lectern` became nullable, `WorldChangeListener.kt:239`), needs follow-up |
| surf-stats | `version/26.1` | surf-core 2.x `SurfCoreApi` server names; surf-player-api clan (`compileOnlyApi`); soft dep `surf-player-paper` | S | [surf-stats#33](https://github.com/SLNE-Development/surf-stats/pull/33) | builds |
| surf-survival-events | `version/26.1` | surf-core 2.x `sendPlayerAwaiting`, `getOfflinePlayer`, `lastKnownName`, offline-player argument; surf-player-api playtime; soft dep `surf-player-paper` | M | [surf-survival-events#21](https://github.com/SLNE-Development/surf-survival-events/pull/21) | builds |
| surf-skills | `version/26.1` | explicit `surf-core-api-common:+` and `surf-player-api:1.0.3` (settings); soft dep `surf-player-paper` | S | [surf-skills#44](https://github.com/SLNE-Development/surf-skills/pull/44) | builds |
| surf-freebuild | `version/26.1` | surf-player-api playtime (`isPlayerAfk`, `AfkStateChangeEvent`); soft dep `surf-player-paper` | S | [surf-freebuild#32](https://github.com/SLNE-Development/surf-freebuild/pull/32) | builds |
| surf-anti-afk-autoclick | `master` | `surf-player-api:1.0.4` playtime, required dep `surf-player-paper` (no `withCore…()`) | S | [surf-anti-afk-autoclick#3](https://github.com/SLNE-Development/surf-anti-afk-autoclick/pull/3) | builds |
| surf-trophy | `version/26.1` | offline-player argument (Paper, Minestom) | S | [surf-trophy#12](https://github.com/SLNE-Development/surf-trophy/pull/12) | builds |
| surf-transaction | `version/26.1` | offline-player argument (Minestom) | S | [surf-transaction#30](https://github.com/SLNE-Development/surf-transaction/pull/30) | builds |
| surf-punish | `version/26.1` | offline-player argument (Minestom) | S | [surf-punish#21](https://github.com/SLNE-Development/surf-punish/pull/21) | builds |
| surf-unstuck | `version/26.1` | Paper `toSurfPlayer()` (removed) | S | [surf-unstuck#10](https://github.com/SLNE-Development/surf-unstuck/pull/10) | builds |
| surf-polar-paper | `version/26.3` | explicit `surf-core-api-paper:2.5.6`, optional `SurfCoreApi.getCurrentServerName()` | S | [surf-polar-paper#6](https://github.com/SLNE-Development/surf-polar-paper/pull/6) | builds, tests pass |
| surf-shop | `version/26.1` | `withCoreCommon()` only, no API calls | S (pin only) | [surf-shop#47](https://github.com/SLNE-Development/surf-shop/pull/47) | builds unchanged; PR only pins 3.0.0 |
| surf-parkour | `version/26.1` | `withCoreCommon()` / `withCoreMinestom()` only | S (pin only) | [surf-parkour#45](https://github.com/SLNE-Development/surf-parkour/pull/45) | builds unchanged; PR only pins 3.0.0 |
| surf-jumppad | `version/26.1` | `withCoreCommon()` / `withCoreMinestom()` only | S (pin only) | [surf-jumppad#17](https://github.com/SLNE-Development/surf-jumppad/pull/17) | builds unchanged; PR only pins 3.0.0 |
| surf-minestom-lobby | `master` | Pterodactyl egg installs `dev.slne.surf.player:surf-player-minestom` | S | [surf-minestom-lobby#10](https://github.com/SLNE-Development/surf-minestom-lobby/pull/10) | egg updated; existing servers must drop the entry and the old jar by hand |
| surf-gitbook | `master` | docs: surf-chat, surf-nametag, surf-settings, surf-core pages (surf-player-api 1.0.3, old packages, old commands) | M | [surf-gitbook#6](https://github.com/SLNE-Development/surf-gitbook/pull/6) | docs only; links point to `feat/surf-core` until the release |
| surf-web | `master` | team wiki command lists (`/nserver`, `/tpoff`, `/god`, `/speed`, `/death`) and the generated panel copy | S | [surf-web#178](https://github.com/SLNE-Development/surf-web/pull/178) | docs only; `/inventory`, `/enderchest` left unchanged (not surf-core commands) |

Rollout notes from the PRs:

- **Permissions:** civilization checks `surf.core.chat.delete` / `surf.core.chat.teleport` (was
  `surf.player.chat.*`). surf-sharding's random teleport no longer dispatches `/ntp`, so it needs
  no network-teleport or admin node any more.
- **Hooks that used to be optional:** surf-lobby, surf-sharding and surf-freebuild treated
  `surf-player-paper` as optional; `surf-core-paper` is a required dependency, so these hooks are
  always on. A server that disables a feature (chat, settings, profile) in 3.0 gets
  `FeatureDisabledException` from that API; guarding with `SurfFeatures.isEnabled(…)` is a possible
  follow-up in those plugins.
- **New enum value:** `SurfServerConnectResult.Status.NO_PROXY` broke an exhaustive `when` in
  surf-sharding (`TransferService.kt`); it is handled like `UNKNOWN_ERROR` there.
- **Building with mavenLocal:** an init script that adds `mavenLocal()` to `allprojects` breaks
  builds with `buildSrc` / `build-logic` (surf-event, surf-odyssey), because a project repository
  there overrides the settings repositories; skip those builds in the init script.

## Not consumers (false positives of earlier searches)

| Repo | Why it showed up | Why nothing changes |
|---|---|---|
| surf-ban-bypass, surf-anticheat, surf-seasonal-events | `surfCoreApi { … }` blocks | That is surf-api's `dev.slne.surf.api.gradle.core` extension (the platform-independent surf-api), not surf-core; no `withCore…()`, no `dev.slne.surf.core` imports. |
| surf-api | `SurfCoreModules` (`surf-core-api-common/paper/velocity/minestom`), `withCore…()` | Defines `withCore…()`; the artifact names are unchanged in 3.0, so the Gradle plugin needs no change. It keeps `+`, which is why every consumer pins 3.0.0. |
| surf-discord | Redis request `DiscordMemberShipRequest` answered for surf-core | Handled by its own PR [SLNE-Development/surf-discord#125](https://github.com/SLNE-Development/surf-discord/pull/125) (class moved to surf-core's package). |
| surf-skills `surf-skill-microservice` | relocation string `dev.slne.surf.core.libs.database` | Only a shading target name, unrelated to the API (the `surf-skill-core-paper` module is a consumer, see above). |

## APIs that no longer exist

Every API member the consumers call exists in 3.0 under its new name. One API was added for them:

- **Teleporting a player to another player across servers.** surf-sharding's random teleport
  (`RandomTeleportCommand.kt`) dispatched `/ntp <player>`, and 3.0 had no public replacement.
  [surf-player#24](https://github.com/SLNE-Development/surf-player/pull/24) adds
  `SurfPlayer.teleportTo(target)` / `SurfPresenceApi.teleport(uuid, target)`
  (`SurfTeleportResult`), which `/surfcore network teleport` uses as well. surf-sharding#8 uses it,
  so **surf-sharding needs a 3.0.0 that includes #24**.
