# Release surf-core 3.0

How `feat/surf-core` becomes the released surf-core 3.0.0: what has to be true first, the merge,
the GitHub steps, what consumers have to change, and what was not verified in game. The cutover of
the live network itself is [deployment-checklist.md](deployment-checklist.md).

## What 3.0 is

This repository (GitHub `SLNE-Development/surf-player`, to be renamed `surf-core`) merged
surf-player (formerly surf-social), surf-core 2.x and seven plugins (surf-essentials,
surf-maintenance, surf-premium, surf-commandcontrol, surf-whitelist, surf-bitmap-provider,
surf-deathmessages), and later surf-transaction, into one Gradle build, `dev.slne.surf.core:*` 3.0.0
([surf-core-merge-plan.md](surf-core-merge-plan.md), §12 phases, §13 consequences):

- one plugin per platform (`surf-core-paper`, `-velocity`, `-minestom`), one microservice, the
  launcher and the MiniPlaceholders expansion;
- published API `surf-core-api-common`, `-paper`, `-velocity`, `-minestom`;
- permission registry, config store with feature switches and change bus, translations (de, en)
  in the database, error reporting to Sentry/GlitchTip, join requirements, one `SurfPlayer` type,
  all team/admin commands below `/surfcore` and `/surfcorevelocity`, English command arguments.

Monitoring (Loki, Prometheus, Grafana, plan §14, [monitoring.md](monitoring.md)) is part of 3.0:
log shipping and `/metrics` in every process, the stack in `infra/monitoring`.

## 1. Before the merge

- [ ] Every phase PR is merged into `feat/surf-core` (including monitoring), and `build.yml` is
      green on `feat/surf-core`.
- [ ] Production-copy start (plan §12, phase D): start the network once against a copy of the
      production database, Redis and the production `plugins/` folders, and walk through
      [deployment-checklist.md](deployment-checklist.md) §4–§10 there. This is the first time the
      config migration, the schema overrides and the clan invite migration see real data.
- [ ] The LuckPerms migration script (kept outside this repository) is extended for 3.0
      (`surf.player.*` → `surf.core.*`, the moved surf-core 2.x nodes, the nodes of the seven
      repos, explicit command list for the default group; mapping in
      [command-migration.md](command-migration.md)) and was dry-run against the production copy.
- [ ] The consumer PRs (section 4) are open and build against a local 3.0.0
      (`./gradlew publishToMavenLocal`), ready to merge right after the release.
- [ ] surf-discord PR SLNE-Development/surf-discord#125 (moved discord-link request classes) is
      ready.
- [ ] The repository secrets `SLNE_RELEASES_REPO_USERNAME` and `SLNE_RELEASES_REPO_PASSWORD` exist
      (they did for the surf-player releases).

## 2. The merge

`version/26.3` is the default branch and the release branch; every push to it runs
`publish.yml`, which publishes `surf-core-api-*` 3.0.0 to reposilite, creates the GitHub release
`v3.0.0` with the jars and pushes `ghcr.io/slne-development/surf-core-microservice:3.0.0` and
`:latest`. Consumers pin `surf-core` in their `libs.versions.toml` (all migration PRs in
[consumers-3.0.md](consumers-3.0.md)) and only move when that line changes; `withCore…()` no
longer exists (surf-api-gradle-plugin 2.5.2). **So the merge is the release; do it on the cutover day, after section 1
and together with the GitHub steps of section 3.**

1. `feat/surf-core` already contains every commit of `version/26.3`, so the merge is a
   fast-forward. Open a PR `feat/surf-core` → `version/26.3` for the record and merge it with a
   **merge commit or fast-forward, never squash**: the imported histories of surf-core and the
   seven repos must stay intact.
2. Watch `publish.yml`: the `Build and test` job, then `Publish artifacts and release` (checks the
   generated service files in the jars, publishes, creates `v3.0.0`), then `Publish microservice
   image`.
3. If Minecraft moves on before the release, create `version/<next>` from `feat/surf-core`
   instead, make it the default branch and leave `version/26.3` on surf-player 1.x. The workflow
   triggers on `version/**`, nothing else changes.
4. A tag `v3.0.0` pushed by hand also runs `publish.yml`; the tag must match the version in
   `gradle.properties`. Use either the branch push or the tag, not both, for one version.
5. After the release, set `version` in `gradle.properties` to the next version on the release
   branch before the next push, otherwise the next push republishes 3.0.0.

Later development happens on short-lived branches with PRs into the version branch. `feat/**`
branches are built and tested but never published.

## 3. GitHub steps

The order matters because GitHub cannot give a name to a repository while another repository of
the organisation has it, and because the launcher (see below) looks up releases in
`SLNE-Development/surf-core`.

1. **Rename the old surf-core repository** (e.g. to `surf-core-2`) and **archive** it. Its release
   tags `v2.x` and its releases stay there, untouched; nothing is deleted.
2. **Rename this repository** `surf-player` → **`surf-core`**. GitHub redirects the old URLs and
   git remotes, but update local remotes anyway:
   `git remote set-url origin https://github.com/SLNE-Development/surf-core.git`. Its tags
   (`v1.0.x` from surf-player) stay; this repository continues with `v3.0.0`.
3. **Archive the seven repositories** surf-essentials, surf-maintenance, surf-premium,
   surf-commandcontrol, surf-whitelist, surf-bitmap-provider and surf-deathmessages, plus
   **surf-transaction** (close its open PR #30 `feat/surf-core-3` first: superseded by the
   merge). Before
   archiving, add one line to each README: "Merged into SLNE-Development/surf-core 3.0, see
   docs/command-migration.md there." Keep their tags and releases (old servers and rollbacks may
   need the jars).
4. **Container image**: if the package `ghcr.io/slne-development/surf-core-microservice` already
   exists (pushed by the old surf-core repository), give this repository write access in the
   package settings ("Manage Actions access") or link it to this repository; otherwise the first
   push fails with `denied`. Same for its visibility (it must be pullable by the hosts).
5. Check the branch protection of `version/26.3` (and `feat/surf-core` until it is deleted) on the
   renamed repository, and that Actions are enabled.
6. After the release: delete `feat/surf-core` once nothing points at it any more.

**Launcher auto-update.** `surf-core-launcher-server` updates the plugins it finds on a server
from GitHub releases of `SLNE-Development/surf-<name>` (`surf-core-paper` →
`SLNE-Development/surf-core`, asset prefix `surf-core-paper`), see [launcher.md](launcher.md).
Launchers without the staged updater take the latest release on every start, so a server still on
surf-core 2.x with such a launcher would download 3.0.0 on its next start, i.e. a partial cutover:
do steps 1–2, the merge and the network cutover in the same maintenance window, and keep the 2.x
servers stopped (or the updater off) in between. The current launcher stages updates in the
background, never crosses a major version without `updates.allow-major-updates`, and follows the
network manifest (`updates.manifest`) when one is configured.

## 4. Consumer upgrade notes

Every plugin that compiles against surf-core 2.x or surf-player breaks on its next build. Known
users (plan §13, incomplete): civilization, surf-stats, surf-lobby, surf-event, surf-skills,
surf-ban-bypass, surf-transaction, surf-seasonal-events, surf-punish, surf-parkour,
surf-jumppad, surf-anticheat, surf-sharding, surf-minestom-lobby, surf-discord and every plugin
using `withCore…()`. The full member-by-member list is in
[command-migration.md, "API changes for dependent plugins"](command-migration.md#api-changes-for-dependent-plugins).

- **Dependencies**: `dev.slne.surf.core:surf-core-api-common` plus the platform module, pinned in
  the consumer's `gradle/libs.versions.toml` (`[versions] surf-core = "3.0.0"`, libraries
  `surf-core-api-<platform>` with `version.ref = "surf-core"`), added as `compileOnly`.
  `withCore…()` was removed in surf-api-gradle-plugin 2.5.2; declare the plugin dependency on
  `surf-core-<platform>` yourself, see the [README](../README.md#installation).
  `dev.slne.surf.player:surf-player-api` and `surf-bitmap-provider-common` are no longer published.
- **Plugin dependency names**: `surf-core-paper`, `surf-core-velocity`, `surf-core-minestom`.
  `surf-player-*`, `surf-essentials`, `surf-maintenance-velocity`, `surf-premium-velocity`,
  `surf-commandcontrol-*`, `surf-freebuild-whitelist`, `surf-bitmap-provider-*` and
  `surf-death-messages` do not exist any more; remove those dependencies (the features are part
  of surf-core and may be switched off per server, see `SurfFeatures`).
- **Packages**: `dev.slne.surf.player.api.*` → `dev.slne.surf.core.api.*`; bitmap
  `dev.slne.surf.bitmap…` → `dev.slne.surf.core.api.bitmap.*`.
- **One player type**: `SurfCommunityPlayer`, `SurfPlayerApi.player(uuid)` and surf-core 2.x's
  `SurfPlayer` class become the value class `SurfPlayer(uuid)` / `SurfCoreApi.player(uuid)`, online
  and offline alike; data comes from capabilities (`isOnline`, `currentServer`, suspending
  `lastKnownName()`, `firstSeen()`, `nameHistory()`, …). `SurfCoreApi.getPlayer`/
  `getOfflinePlayer` are replaced by `player(uuid)`, `onlinePlayer(name)` and `player(name)`.
- **Command arguments**: `surfPlayerArgument`/`surfOfflinePlayerArgument` → `playerArgument`/
  `offlinePlayerArgument` (vanish-aware); `Player.toSurfPlayer()` → `Player.surfPlayer`.
- **Visibility**: `CorePlayerStatusAccess`/`PlayerAccessHandler` are gone; use
  `SurfCoreApi.canSee(viewer, player)`.
- **Join gates**: plugins that kicked players in their own login listener can register a
  `JoinRequirement` instead ([join-requirements.md](join-requirements.md)).
- **Feature switches**: a feature's entry point throws `FeatureDisabledException` on a server
  where it is switched off; check `SurfFeatures.isEnabled("<feature>")` where that can happen.
- **Standalone**: `SurfServerConnectResult.Status.NO_PROXY` is new; `SurfCoreApi.isStandalone`.
- **Permissions** in other plugins that check surf-player or surf-core nodes: see
  [command-migration.md](command-migration.md).
- **surf-discord**: must ship #125 together with the cutover (class names of the membership
  request).

Consumer PRs are opened per repository after the release is approved (plan §12, phase D), and
merged right after `publish.yml` published 3.0.0.

## 5. Not verified in game

Build and unit tests are green; the items below were not exercised on a running network (or only
partly) and are the focus of the production-copy start:

- **Minestom**: the local Minestom lobby could not start (its surf-api library hashes no longer
  matched reposilite), so the Minestom plugin, the essentials Minestom port, Minestom's
  `/surfcore` subtrees and the Minestom config migration were not run in game.
- **Two proxies**: maintenance countdowns, kicks and messages across proxies, queue transfers
  between proxies, `/surfcorevelocity` on more than one proxy.
- **Join requirements end to end**: discord-link against the real surf-discord bot (link lookup
  and server membership), the backend join check from a second proxy, the restart gate during a
  countdown.
- **Config migration with production files**: every feature's YAML migration ran only with test
  configs; the not-migrated features (maintenance, premium, essentials restart) need manual values.
- **Schema overrides and data migrations against production data**: `SURF_CORE_SCHEMA_*`, the
  clan invite opt-out migration, the deathmessages data in the microservice schema, the
  transaction tables in schema `surf-transaction` (names match surf-web's schema file, but the
  microservice never ran against the production database).
- **Transaction in game**: `/balance`, `/pay` (confirmation dialog), `/surfcore transaction …`,
  payment notifications across servers, the PlaceholderAPI expansion and a Tebex deposit were not
  tried on a running network.
- **Secrets from the environment**: Twitch (content creator), OpenAI (AI moderation), the
  Minecraft auth token (`/link`) and the Discord bot token were never set to real values.
- **GlitchTip**: delivery to the real instance, the offline cache and the plugin attribution of
  other plugins' errors.
- **Standalone mode** on a real build server.
- **Monitoring**: log shipping and metrics with game servers (only the monitoring stack itself
  ran locally).
- **LuckPerms migration** on real data, and LuckPerms' suggestion of the registered nodes on
  Velocity and Minestom.
- **CI publish path**: `publish.yml` only runs on `version/*` and tags, so the publish, release
  and image jobs have not run yet; the first run is the release itself. `build.yml` runs on this
  repository's PRs. The workflows were not checked with actionlint (no local actionlint).
- **Launcher** with the renamed repository (section 3).
