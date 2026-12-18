# surf-core

The core of the SLNE network: player registry and sessions, servers and transfers, chat, friends,
clans, tab list, nametags, profiles, settings, vanish, playtime, queue, minimap integration,
content creators, account linking, essentials, maintenance, premium, commandcontrol, discord-link,
deathmessages, bitmap text and transactions (currencies, balances, `/pay`), shipped as one plugin per platform (Paper, Minestom, Velocity) and
one microservice. Configuration and translations live in the database, errors go to
Sentry/GlitchTip.

surf-core 3.0 merged the former surf-player monorepo, surf-core 2.x and the plugins
surf-essentials, surf-maintenance, surf-premium, surf-commandcontrol, surf-whitelist,
surf-bitmap-provider, surf-deathmessages and surf-transaction. Upgrading: [docs/release-3.0.md](docs/release-3.0.md).

Other plugins integrate through the platform-independent API `surf-core-api-common` plus one
platform module (`surf-core-api-paper`, `-velocity`, `-minestom`).

## Installation

Pin the surf-core version in your project's version catalog, `gradle/libs.versions.toml`, and
list the modules you need (the platform modules include `surf-core-api-common`):

```toml
[versions]
surf-core = "<newest version>"

[libraries]
surf-core-api-common = { module = "dev.slne.surf.core:surf-core-api-common", version.ref = "surf-core" }
surf-core-api-paper = { module = "dev.slne.surf.core:surf-core-api-paper", version.ref = "surf-core" }
surf-core-api-velocity = { module = "dev.slne.surf.core:surf-core-api-velocity", version.ref = "surf-core" }
surf-core-api-minestom = { module = "dev.slne.surf.core:surf-core-api-minestom", version.ref = "surf-core" }
```

```kotlin
repositories {
    maven("https://reposilite.slne.dev/releases") // surf-api's Gradle plugin already adds it
}

dependencies {
    compileOnly(libs.surf.core.api.paper) // or common, velocity, minestom
    testImplementation(libs.surf.core.api.paper) // only if the module's tests need it
}
```

surf-api's Gradle plugin no longer knows about surf-core (`withCore…()` was removed in
surf-api-gradle-plugin 2.5.2). Declare the plugin dependency yourself so surf-core is loaded before
your plugin:

```kotlin
// Paper (import dev.slne.surf.api.gradle.util.registerRequired)
surfPaperPluginApi {
    serverDependencies {
        registerRequired("surf-core-paper")
    }
}

// Minestom
minestomPluginFile {
    pluginDependencies {
        register("surf-core-minestom")
    }
}

// Velocity
velocityPluginFile {
    pluginDependencies {
        register("surf-core-velocity")
    }
}
```

## The API in one minute

There are two ways into the API, and every feature follows the same shape.

**A player and what they have** — `SurfPlayer`:

```kotlin
val player = SurfCoreApi.player(uuid)          // or SurfPlayer(uuid)

player.isOnline
player.currentServer?.name
player.clan()                                  // the player's clan, or null
player.sendFriendRequest(other)                // a sealed result
player.isVanished
player.setting(SettingKeys.CHAT_PINGS)
player.totalPlaytime()
player.enqueue("survival")
player.nameHistory()
```

`SurfPlayer` (`dev.slne.surf.core.api.player`) is a value class around the player's `UUID`,
online or offline, that implements one capability per feature (`ClanCapability`,
`FriendsCapability`, `VanishCapability`, …) plus `PresenceCapability` (online state) and
`HistoryCapability` (stored name, IP and skin history). Creating it is free.

**A feature as a whole** — `Surf<Feature>Api`:

```kotlin
SurfClanApi.findClanByTag("SLNE")
SurfTabApi.registerPlaceholder(OnlineStaffPlaceholder)
SurfQueueApi.queue("survival").pause()
```

`SurfCoreApi` lists all of them (`SurfCoreApi.clans`, `SurfCoreApi.tab`, …) next to the network
functions (servers, proxies, online players, events).

| Feature           | Entry point             | Player capability          | Paper | Minestom | Velocity |
|-------------------|-------------------------|----------------------------|:-----:|:--------:|:--------:|
| Chat              | `SurfChatApi`           | `ChatCapability`           | ✓     | ✓        |          |
| Clans             | `SurfClanApi`           | `ClanCapability`           | ✓     | ✓        | ✓        |
| Friends           | `SurfFriendsApi`        | `FriendsCapability`        | ✓     | ✓        |          |
| Tab list          | `SurfTabApi`            | `TabCapability`            | ✓     | ✓        |          |
| Nametags          | `SurfNametagApi`        | `NametagCapability`        | ✓     | ✓        |          |
| Vanish            | `SurfVanishApi`         | `VanishCapability`         | ✓     | ✓¹       | read¹    |
| Settings          | `SurfSettingsApi`       | `SettingsCapability`       | ✓     | ✓        | ✓        |
| Profile           | `SurfProfileApi`        | `ProfileCapability`        | ✓     | ✓        |          |
| Playtime          | `SurfPlaytimeApi`       | `PlaytimeCapability`       | ✓     | ✓        |          |
| Queue             | `SurfQueueApi`          | `QueueCapability`          | ✓     | ✓        | ✓        |
| Minimap           | `SurfMinimapApi`        | `MinimapCapability`        | ✓     | ✓        |          |
| Content creators  | `SurfContentCreatorApi` | `ContentCreatorCapability` | ✓     | ✓        |          |
| Account links     | `SurfConnectionApi`     | `ConnectionCapability`     | ✓     | ✓        | ✓        |
| Transactions      | `SurfTransactionApi`    | `TransactionCapability`    | ✓     | ✓        | ✓        |
| Texts (i18n)      | `SurfTranslationsApi`   | —                          | ✓     | ✓        | ✓        |

¹ Players vanish only on Paper (`/vanish`); Minestom hides them as well, and every platform reads
the network-wide state (`isVanished`, `vanishedPlayers()`).

Calling a feature that the running platform does not provide throws `FeatureDisabledException`
(an `IllegalStateException`, not an `Error`), as does the entry point of a feature switched off per
server (see [docs/config-store.md](docs/config-store.md)). `SurfFeatures.isEnabled` tells
beforehand; for an API the platform does not provide at all it answers `false` once that API was
first touched. Features without a mark in the table may still answer on that platform (most are
implemented in shared code), but only the marked platforms are supported.

### Conventions

- **Players are identified by `UUID`.** The API never takes platform types such as Bukkit's
  `Player`.
- **`suspend` means network.** Members that may talk to the microservice or Redis are `suspend`;
  call them from a coroutine, never blocking on the main thread. Non-suspending members answer
  from state cached on the current server.
- **Expected failures are sealed results**, so the compiler makes you handle every case; results
  and enums may gain variants in minor releases, so keep an `else` branch.
- **Registrations return a `SurfRegistration`**: unregister it when your plugin is disabled.
- **`@InternalSurfCoreApi` is not for you**: using such a member is a compile error, and opting
  in means your plugin may break with any update.
- **Events extend surf-api `SurfEvent`** and are received through the surf-api event bus.
- **Listeners are `fun interface`s**, so a lambda is enough.

The full rules for contributors are in [docs/api-conventions.md](docs/api-conventions.md).

## Features

### Chat

```kotlin
SurfChatApi.registerChatProcessor(object : PreChatProcessor {
    override val order = 100

    override fun process(context: MessageContext): MessageContext {
        // modify or cancel the message before it is delivered
        return context
    }
})

val ignored = SurfCoreApi.player(uuid).ignoreList()
val history = SurfChatApi.lookupHistory(filter)
```

`PreChatProcessor`s run before a message is delivered and may change or cancel it,
`PostChatProcessor`s run afterwards, and a `MessageRedirector` can take over delivery entirely.

### Clans

```kotlin
val player = SurfCoreApi.player(uuid)

when (val result = player.createClan(name = "Warriors", tag = "WAR")) {
    is ClanCreationResult.Success -> result.clan.invite(invitee = friendUuid, invitedBy = uuid)
    else -> {}
}

player.clanInvites()
// Whether a player accepts clan invites is the setting `clan:invites`.
player.saveSetting(SettingKeys.CLAN_INVITES, false)

SurfClanApi.registerListener(ClanCreatedListener { clan -> logger.info("${clan.name} was created") })
```

### Friends

```kotlin
val player = SurfCoreApi.player(uuid)

when (val result = player.sendFriendRequest(targetUuid)) {
    is FriendRequestCreateResult.Success -> {}
    is FriendRequestCreateResult.AlreadyFriends -> {}
    is FriendRequestCreateResult.AlreadySentFriendRequest -> {}
    is FriendRequestCreateResult.AlreadyReceivedFriendRequest -> {}
    is FriendRequestCreateResult.OnCooldown -> println("retry in ${result.remaining}")
    is FriendRequestCreateResult.Blocked -> {}
    is FriendRequestCreateResult.RequestsDisabled -> {}
}

player.friendships.forEach { println(it.friend.uuid) }
player.onlineFriendUuids
```

Declining or withdrawing a request puts the sender on a cooldown for that target, and players
who ignore each other cannot exchange requests.

### Tab list

```kotlin
object OnlineStaffPlaceholder : TabPlaceholder {
    override val tagName = "online_staff"
    override val updates = UpdateCondition.Every(10.seconds)
    override fun value() = Component.text(onlineStaffCount())
}

SurfTabApi.registerPlaceholder(OnlineStaffPlaceholder)
SurfCoreApi.player(uuid).broadcastTabEntryUpdate()
```

Registered placeholders are available as `<online_staff>` in tab list templates. Use
`UpdateCondition.OnDemand` with `SurfTabApi.invalidate(...)` for values that only change on known
events. The condition only decides when an update starts: every update reads every placeholder in
the templates, so `value()` must be cheap. `TabEntryRenderEvent` lets you change a player's tab list name and order.

### Nametags

```kotlin
val player = SurfCoreApi.player(uuid)

player.setNametagVisibility(NametagVisibility.NEVER)
player.resetNametagVisibility()
```

Nametags are per-viewer scoreboard teams with one player each, so only `ALWAYS` and `NEVER` (and
the collision rules `ALWAYS`/`NEVER`) make a difference; the team-relative values collapse to them.
A player that another plugin puts into a real scoreboard team conflicts with the nametag team: the
client keeps a name in one team only, so the team packet sent last wins.

### Vanish

```kotlin
if (SurfCoreApi.player(uuid).isVanished) return

val vanished = SurfVanishApi.vanishedPlayers()
```

`PlayerVanishEvent` and `PlayerReappearEvent` are fired when a player's vanish state changes.

### Settings

```kotlin
val player = SurfCoreApi.player(uuid)

if (player.setting(SettingKeys.CHAT_PINGS)) playPing()
player.saveSetting(SettingKeys.DIRECT_MESSAGES, false)
player.openSettingsMenu()

SurfSettingsApi.createSetting(SettingKey.ofBoolean(key("myplugin", "toggle"), defaultValue = true))
```

`setting` answers from the settings cached on this server; `loadSetting` loads them first, for
example for offline players.

### Playtime

```kotlin
val player = SurfCoreApi.player(uuid)

player.totalPlaytime()             // seconds, including the running session
player.playtimeOnServer("Survival")
player.isAfk
player.loginStreak()
```

`AfkStateChangeEvent` is fired when a player becomes or stops being AFK.

### Profile

```kotlin
SurfCoreApi.player(uuid).openProfileMenu()
```

### Queue

```kotlin
val player = SurfCoreApi.player(uuid)

player.enqueue("survival")
player.queuePosition("survival")   // 1-based (1 = next in line), null if not queued

SurfQueueApi.queue("survival").pause()
```

### Minimap

```kotlin
SurfMinimapApi.levelId(Key.key("minecraft:overworld"))
SurfCoreApi.player(uuid).minimapLevelId()
```

### Content creators

```kotlin
SurfContentCreatorApi.registerStateChangeListener { playerUuid, platform, state ->
    // a creator went live or offline
}

val player = SurfCoreApi.player(uuid)
if (player.isLive) sendMessage(player.liveTag())
```

### Account links

```kotlin
val player = SurfCoreApi.player(uuid)

player.discordConnection()
player.twitchConnection()
```

### Transactions

```kotlin
val user = SurfCoreApi.player(uuid).transactionUser // or TransactionUser.byUuid(uuid)

user.deposit(BigDecimal("100"), Currency.default())
val balance = user.balance(Currency.default())
```

The former surf-transaction API, kept as it was apart from the package
(`dev.slne.surf.core.api.transaction`): accounts, currencies, transfers and durable pending
reservations. Details in [docs/imported/surf-transaction.md](docs/imported/surf-transaction.md);
the Tebex deposit command in [docs/transaction-funken-currency.md](docs/transaction-funken-currency.md).

### Texts of your plugin (i18n)

```kotlin
override fun onLoad() {
    SurfTranslationsApi.registerTranslations("lobby", javaClass.classLoader)   // i18n/lobby/{de,en}.yml
}

SurfCoreApi.sendTranslated(player, "lobby.welcome", "player" to player.name())
val lore = SurfTranslationsApi.translate(SurfTranslationsApi.language(player), "lobby.menu.lore")
```

Plugins ship their texts like surf-core does: in each player's language, editable live with
`/surfcore i18n set`, stored in the network's table. Files, rules and the test helper
(`dev.slne.surf.core:surf-core-i18n`, `TranslationFiles.problems`) are in
[docs/translations.md §9](docs/translations.md#9-texts-of-other-plugins).

`PlayerLanguageChangeEvent` (previous and new language) is fired on the player's proxy and current
server when their language changes, so texts rendered ahead (scoreboards, menus, lore) can be
rendered again without waiting for a reconnect.

### Join requirements

```kotlin
JoinRequirements.register("my-plugin:event-only") { attempt ->
    if (attempt.hasPermission("myplugin.event")) null else Component.text("Only during the event")
}
```

A requirement returns `null` to let the player in or the reason shown on the kick screen. The proxy
and the target backend both check; see [docs/join-requirements.md](docs/join-requirements.md).

## Project layout

| Directory | Artifact | Content |
|-----------|----------|---------|
| `api/common` | `surf-core-api-common` (published) | Platform-independent API |
| `api/paper`, `api/velocity`, `api/minestom` | `surf-core-api-<platform>` (published) | Command arguments and platform conveniences |
| `monitoring` | `surf-core-monitoring` (published) | Error reporting, metrics and log shipping (`dev.slne.surf.monitoring`) |
| `i18n` | `surf-core-i18n` (published) | Translation engine (`dev.slne.surf.core.i18n`); plugins check their text files with it in tests |
| `core/core-common` | `surf-core-core-common` | Code shared by the plugins and the microservice |
| `core/core-client` | `surf-core-core-client` | Platform-independent plugin logic |
| `runtime/paper` | `surf-core-paper` | Paper plugin |
| `runtime/minestom` | `surf-core-minestom` | Minestom plugin |
| `runtime/velocity` | `surf-core-velocity` | Velocity plugin |
| `runtime/microservice` | `surf-core-microservice` | Microservice (Docker image `ghcr.io/slne-development/surf-core-microservice`) |
| `runtime/placeholder-expansion` | `surf-core-placeholder-expansion` | MiniPlaceholders expansion (Velocity) |
| `runtime/launcher`, `runtime/launcher-api` | `surf-core-launcher-server`, `surf-core-launcher-api` | Server launcher ([docs/launcher.md](docs/launcher.md)) |
| `infra/monitoring` | – | Monitoring stack (Prometheus, Loki, Grafana, Alertmanager, Alloy) |
| `docker/test-network` | – | Local test network (see its README) |
| `test/error-dummy-plugin` | `surf-error-dummy` | Standalone Paper plugin that throws on purpose, for the error reporting test ([error-reporting.md](docs/error-reporting.md)); not part of the root build |

## Documentation

| Topic | Document |
|---|---|
| Commands and permissions | [command-conventions.md](docs/command-conventions.md), [command-migration.md](docs/command-migration.md), [essentials-permissions.md](docs/essentials-permissions.md) |
| API rules | [api-conventions.md](docs/api-conventions.md) |
| Wire protocol (RPC, Redis keys, tables) | [protocol.md](docs/protocol.md) |
| Configuration in the database, feature switches | [config-store.md](docs/config-store.md), [change-events.md](docs/change-events.md) |
| Translations | [translations.md](docs/translations.md) |
| Error reporting | [error-reporting.md](docs/error-reporting.md) |
| Monitoring (Loki, Prometheus, Grafana) | [monitoring.md](docs/monitoring.md) |
| Join requirements, maintenance, discord-link | [join-requirements.md](docs/join-requirements.md) |
| commandcontrol | [commandcontrol.md](docs/commandcontrol.md) |
| Cutover runbook | [deployment-checklist.md](docs/deployment-checklist.md) |
| Launcher (start wrapper, plugin updates, manifest) | [launcher.md](docs/launcher.md) |
| Release 3.0 | [release-3.0.md](docs/release-3.0.md) |

## Building

```shell
./gradlew build
```

Requires Java 25. `build` runs the tests and builds the release jars (`runtime/*/build/libs/*-all.jar`);
after every release `shadowJar` (Paper, Velocity, Minestom, microservice) the task `verifyReleaseJar`
checks that the jar contains every service file and RPC descriptor KSP generates for it (KSP has
produced jars without them). Parallel project execution is off in `gradle.properties` for the same
reason. CI and local builds run the same checks.

The microservice image packs the verified jar:

```shell
./gradlew :surf-core-microservice:prepareMicroserviceImageContext
docker build -f runtime/microservice/Dockerfile runtime/microservice/build/docker-context
```

House libraries (surf-api and its Gradle plugin, surf-redis, surf-rabbitmq, surf-database-r2dbc,
surf-microservice, surf-punish) are pinned in `gradle/libs.versions.toml`, also where the surf
Gradle plugins add them with `+`; a dynamic house-library version without a pin fails the build.
To update one, change its version there (for surf-api-gradle-plugin also the settings plugin in
`settings.gradle.kts`) and check `./gradlew buildEnvironment` and `dependencies`.

CI: `.github/workflows/build.yml` builds and tests every pull request and every push to
`feat/**`; `.github/workflows/publish.yml` publishes only from `version/*` branches and `v*` tags.
It builds once and releases exactly those jars and that image, and refuses a version whose tag
already points at another commit: raise `version=` in `gradle.properties` with every release.
