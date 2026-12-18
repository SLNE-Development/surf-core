# Migrating a plugin to surf-core 3.4

surf-core 3.4 changes the server identity, the network events and the playtime server key. The
changes below break source compatibility; each section says what to change. Plugins that use none
of the named types need no change.

## Network events: one event system (surf-api)

surf-core 3.3 had a second event system next to surf-api's: `SurfCoreApi.registerListener`,
`subscribe` and `fireEvent` with `dev.slne.surf.core.api.event.SurfEvent`. It is gone. Every
network event is now a surf-api event (`dev.slne.surf.api.core.event.SurfSyncEvent`) and is
received through surf-api's `SurfEventBus`, which also unregisters listeners again, dispatches to
supertypes and isolates failing handlers.

| 3.3                                                          | 3.4                                                                                       |
|--------------------------------------------------------------|-------------------------------------------------------------------------------------------|
| `SurfCoreApi.registerListener(listener)` + `dev.slne.surf.core.api.event.SurfEventHandler` | `SurfEventBus.registerListeners(listener)` + `dev.slne.surf.api.core.event.SurfEventHandler`; call `SurfEventBus.unregisterListeners(listener)` in `onDisable` |
| `SurfCoreApi.subscribe(Event::class) { … }`, `SurfCoreApi.subscribe<Event> { … }` (`api.util`) | `val handle = SurfEventBus.on<Event> { … }`; later `SurfEventBus.unregisterListeners(handle)` |
| `SurfCoreApi.fireEvent(event)`                               | removed: only surf-core fires network events                                              |
| `api.event.SurfPlayerConnectEvent(player, name)`             | `api.player.event.SurfPlayerGlobalConnectEvent(playerUuid, name, sessionId, proxyName, serverName, transferred)` |
| `api.event.SurfPlayerDisconnectEvent(player, name, lastServer)` | `api.player.event.SurfPlayerGlobalDisconnectEvent(playerUuid, name, sessionId, proxyName, lastServerName)` |
| —                                                            | `api.player.event.SurfPlayerServerSwitchEvent(…, fromServerName, toServerName)`           |
| —                                                            | `api.player.event.SurfPlayerGroupConnectEvent` / `SurfPlayerGroupDisconnectEvent(…, group, serverName)` |
| `api.event.SurfServerStartEvent`, `SurfServerOnlineEvent`, `SurfServerStoppingEvent` | same names in `api.server.event` (common supertype `SurfServerLifecycleEvent`) |
| `api.event.SurfPlayerEvent`, `CancellableSurfEvent`, `CancellableSurfPlayerEvent` | removed (`SurfPlayerPresenceEvent` is the supertype of the player events; network events cannot be cancelled) |
| `api.event.redis.SurfEventFireRedisEvent`                    | removed from the API (internal wire format)                                               |

What the events mean now:

- **Global connect** is fired once per network connection, when the player arrived on their
  first backend server (3.3: already at login, also for logins that failed afterwards).
- **Global disconnect** is fired exactly once for every global connect, after the session was
  removed. Closing an outdated connection (reconnect, double login) fires nothing (3.3: a
  disconnect for a player who was still online). Sessions of a crashed proxy or standalone server
  are closed by another node, which fires the disconnect then.
- **Server switch** is new: fired when the player moved to another backend server.
- **Group connect/disconnect** are new. A group is the `category` of a server. They are fired
  around the global events and around a switch between servers of different groups.
- A proxy-to-proxy transfer is still a disconnect from the old proxy and a connect, with
  `transferred = true`, through the new one.
- All of them are called on a Redis listener thread on every server and proxy. See the KDoc of
  `SurfPlayerPresenceEvent` for ordering.

```kotlin
object JoinListener {
    @SurfEventHandler
    fun onJoin(event: SurfPlayerGlobalConnectEvent) {
        if (event.transferred) return
        logger.info("${event.name} joined on ${event.serverName}")
    }
}

// onEnable
SurfEventBus.registerListeners(JoinListener)
// onDisable
SurfEventBus.unregisterListeners(JoinListener)
```

## Server identity: the name, and servers that are not running

A server's identity is its **name** (`serverName` in its `config.yml`, `CommonSurfServer.name`).
The display name is only for showing; the `uuid` may change when the config file is lost.

- `SurfCoreApi.getServerByName`, `getServers`, `getServerByCategory`, `getProxies`, ... answer
  only for servers that are running **now**: an entry disappears 30 s after the server stopped
  sending heartbeats (3.3: a crashed server stayed `RUNNING` until a server with the same name
  started again). `getServerWithLeastPlayers` only picks `RUNNING` servers.
- New: `suspend SurfCoreApi.knownServer(name)` and `knownServers()` return `KnownSurfServer`
  (name, display name, category, proxy, first/last seen) from a persistent catalog, also for
  servers that are not running. `KnownSurfServer.running()` gives the live entry if there is one.
- `SurfServer.current()` / `SurfProxyServer.current()` no longer throw when Redis lost the
  registry; the own entry is kept locally.

## Playtime per server: the server name instead of the display name

| 3.3                                                         | 3.4                                                                     |
|-------------------------------------------------------------|-------------------------------------------------------------------------|
| `player.playtimeOnServer("Survival")` (display name)        | `player.playtimeOnServer("survival-1")` (server name), or the overloads `playtimeOnServer(server: CommonSurfServer)` / `playtimeOnServer(server: KnownSurfServer)` |
| `SurfPlaytimeApi.getPlaytimeByServer(uuid, displayName)`    | `getPlaytimeByServer(uuid, serverName)`                                 |
| `PlaytimeSession.server` = display name                     | `PlaytimeSession.server` = server name; show it with `SurfCoreApi.knownServer(server)?.displayName ?: server` |
| `PlaytimeFilter(servers = setOf(displayName))`              | `PlaytimeFilter(servers = setOf(serverName))`                           |

Renaming a server's display name no longer splits its playtime. Stored sessions are mapped to the
name when the server starts with 3.4; sessions of display names no server uses any more keep
their display name as `server`.

## API shape: removed, moved and internal types

3.4 tightens what the API modules publish (see `docs/api-conventions.md`, "API evolution").

| 3.3                                                                 | 3.4                                                                     |
|---------------------------------------------------------------------|-------------------------------------------------------------------------|
| `api.shrieker.Report`, `api.shrieker.type.ReportType`               | removed (shrieker has no API; nothing created or read reports)          |
| `api.server.type.SurfServerType`                                    | removed (unused); use `CommonSurfServer.isProxy()` / `isBackend()`      |
| `api.nametag.nametag.Nametag`, `nametag { }`, `NametagDsl`          | removed from the API (no API method took or returned them)              |
| `api.chat.message.MessageValidationResult`, `MessageValidationError` | removed from the API (only surf-core's chat validation used them)       |
| `api.chat.functionality.Functionalities`                            | removed from the API (wire format of the chat settings per server)      |
| `api.settings.setting.PlayerSetting`                                | removed from the API; read values with `SurfSettingsApi` / `SettingsCapability` |
| `api.playtime.session.PlaytimeStreakPause`                          | removed from the API (no API method returned it)                        |
| `api.server.state.SurfServiceStatus`                                | moved to `surf-core-launcher-api` (`dev.slne.surf.core.launcher.api`)   |
| `SurfChatApi.logMessage(data)`, `SurfChatApi.passAutoMod(data)`     | removed: surf-core logs and moderates every chat message itself         |
| Paper: `PluginManager.getOrCreatePermission(name)`                  | removed; `CommonSurfServer.permission` is the plain string `surf.core.server.<name>` on every platform and no longer registers a Bukkit permission (unregistered permissions default to operators, as the registered ones did) |
| `SurfFeatures.install`, `SurfFeatures.guard`, `requiredFeatureService`, `CommandArgumentLookups`, `SignedMessageSignatureSerializer` | `@InternalSurfCoreApi`: using them is a compile error unless the plugin opts in with `@OptIn(InternalSurfCoreApi::class)`, accepting that they change without notice |

`surf-core-api-common` no longer puts surf-redis on the compile classpath of plugins (the API has
no Redis types since the network events moved to surf-api). A plugin that uses surf-redis itself
declares it, e.g. with `surfCoreApi { withSurfRedis() }` / `surfPaperPluginApi { withSurfRedis() }`.

## Servers: interfaces, new names, live player counts

`SurfServer`, `SurfProxyServer` and `CommonSurfServer` are interfaces now (3.3: `@Serializable`
data classes). Only surf-core creates them; their wire format is internal. 3.3 and 3.4 nodes do
not work together (other Redis keys and payloads): update the whole network at once.

| 3.3                                                     | 3.4                                                                      |
|---------------------------------------------------------|--------------------------------------------------------------------------|
| `SurfServer(...)`, `server.copy(...)`, `componentN()`    | removed: look servers up through `SurfCoreApi`                           |
| `SurfServer.serializer()`, `CommonSurfServer.serializer()` | removed: store the server's `name` and look it up again                |
| `server.uuid: SerializableUUID`, `startedAt: SerializableOffsetDateTime`, `address: SerializableInetSocketAddress` | plain `UUID`, `OffsetDateTime`, `InetSocketAddress` (same JVM types) |
| `server.getPlayers()`, `server.getPlayerCount()`        | `server.players`, `server.playerCount` (live)                            |
| `maxPlayers - getPlayers().size`                        | `server.freeSlots`                                                       |
| `state == SurfServerState.RUNNING`                      | `server.isJoinable`                                                      |
| `server.category == "lobby"`                            | `server.isIn("lobby")`                                                   |
| a `when` over `CommonSurfServer` with two branches      | needs an `else` branch (the interface is no longer `sealed`)             |
| `SurfCoreApi.getCurrentServerName()` / `…Category()` / `…DisplayName()` | `currentServerName()` / `currentServerCategory()` / `currentServerDisplayName()` |
| `SurfCoreApi.getCurrentServer()`, `getCurrentProxy()`, `SurfServer.current()`, `SurfProxyServer.current()` | `currentServer()`, `currentProxy()` (throw `IllegalStateException` on the wrong platform, now documented), or `currentServerOrNull()` / `currentProxyOrNull()` |
| `CommonSurfServer.current()`                            | `SurfCoreApi.currentCommonServer()`                                      |
| `getServerByName(name)`, `SurfServer[name]`             | `server(name)`                                                           |
| `getProxyServerByName(name)`                            | `proxy(name)`                                                            |
| `getCommonServerByName(name)`, `CommonSurfServer[name]` | `commonServer(name)`; new: `commonServer(uuid)`                          |
| `getServerByCategory(category): ObjectSet`              | `serversIn(category): Set`; new: `proxiesIn(category)`                   |
| `getServerWithLeastPlayers(category)`                   | `serverWithLeastPlayers(category)`                                       |
| `getServers()`, `getProxies()`, `getCommonServers()` (`ObjectSet`) | `servers()`, `proxies()`, `commonServers()` (`Set`, immutable snapshots) |

The old `SurfCoreApi` names and the companion helpers still exist, deprecated with a
`ReplaceWith`, and stay at least until the next major version. The server properties are a snapshot of the registry
entry at lookup time; `players`, `playerCount` and `freeSlots` are live (see the KDoc of
`CommonSurfServer`). Two snapshots of one server taken before and after a state change are not
equal: compare servers by `name`.

## Moving players: one result type, groups and permissions

`PresenceCapability.send(server)` and `send(proxy)` (and `SurfPresenceApi.send`) return one sealed
type, `dev.slne.surf.core.api.server.connection.SurfConnectResult`, for servers and proxies.

| 3.3 (`SurfServerConnectResult` / `SurfProxyServerConnectionResult`) | 3.4 `SurfConnectResult` |
|------------------------------------------------------|----------------------------------------------|
| `isSuccessful()`, `SUCCESS`                          | `isSuccessful` (property), `Connected`       |
| `ALREADY_CONNECTED`                                  | `AlreadyConnected`                           |
| `CONNECTION_IN_PROGRESS`, `ALREADY_TRANSFERRING`     | `InProgress`                                 |
| `SERVER_NOT_FOUND`                                   | `ServerNotFound`                             |
| `NO_PROXY`                                           | `NoProxy`                                    |
| `CONNECTION_CANCELLED` + `deniedBy` + `velocityMessage` | `Denied(requirement, reason)`; `isServerFull` for `max-players` |
| `SERVER_DISCONNECTED` + `velocityMessage`            | `Kicked(reason)`                             |
| `UNKNOWN_ERROR`, `ERR_UNKNOWN`                       | `Failed(reason)`                             |
| — (was `UNKNOWN_ERROR`)                              | `PlayerOffline`                              |
| `SurfTeleportResult.TransferFailed(result: SurfServerConnectResult)` | `TransferFailed(result: SurfConnectResult)` |

New variants may be added in minor releases: give every `when` over the result an `else` branch.
The old classes are surf-core's internal wire format now.

New on `PresenceCapability` / `SurfPresenceApi`:

- `sendToCategory(category)`: sends the player to the joinable server of the group with the
  fewest players that has a free slot (chosen by surf-core, no own selection needed).
- `hasPermission(permission)`: the player's permission in the network, online or offline
  (LuckPerms).
- `isOn(server)` and `isInCategory(category)`: where the player is, without comparing names.

## Registrations return a handle

Everything a plugin registers can be removed again, so a disabled or reloaded plugin is not called
any more and its class loader is not kept. The registering functions return a
`dev.slne.surf.core.api.SurfRegistration` (an `AutoCloseable`); call `unregister()` in `onDisable`.

| 3.3                                                         | 3.4                                                              |
|-------------------------------------------------------------|------------------------------------------------------------------|
| `SurfChatApi.registerChatProcessor(pre)` / `(post)`: `Unit` | returns `SurfRegistration`                                       |
| `SurfChatApi.registerMessageRedirector(r)`: `Unit`          | returns `SurfRegistration`                                       |
| `SurfContentCreatorApi.registerStateChangeListener(l)`: `Unit` | returns `SurfRegistration` (`unregisterStateChangeListener` stays) |
| `SurfQueueApi.availableSlotsProvider = provider` (`var`, last writer wins) | `val handle = SurfQueueApi.replaceAvailableSlotsProvider(provider)`; `handle.unregister()` puts back the provider below it (the property is read-only) |

Source code that ignored the old `Unit` result compiles unchanged; compiled plugins must be
rebuilt. `MessageRedirector` and `SurfQueueAvailableSlotsProvider` are `fun interface`s now, so a
lambda is enough. `SurfTranslationsApi.registerTranslations` needs no handle: the texts are read
once (the class loader is not kept) and registering the namespace again replaces them.

## Mutable API objects

| 3.3                                                       | 3.4                                                                |
|-----------------------------------------------------------|--------------------------------------------------------------------|
| `MessageContext` data class (`copy`, `componentN`, value `equals`) | a plain class: create a new `MessageContext(...)` instead of `copy` (the old `copy` shared the `viewers` set anyway) |
| `StreamingPlatform` data class, `state` settable by plugins, `equals` includes `state` | a plain class; `equals`/`hashCode` by `type` and `name`; `state` is read-only for plugins |
| `PlaytimeSession.endTime` settable by plugins, `equals` includes the moving `endTime` | `endTime` is read-only for plugins; `equals`/`hashCode` by `sessionId`; new: `duration` (`kotlin.time.Duration`) |
| `ClanCreateBuilder` data class (`copy` lost the builder state) | a plain class                                                    |

## Default arguments and growing enums

Interface methods no longer have default arguments (adding a parameter later would break compiled
plugins through the generated `$default` bridge). Each former default is an overload with the
short signature, so source code calling without the argument compiles unchanged; compiled plugins
must be rebuilt:

- `SurfCoreApi.knownPlayerNames(prefix)` / `knownPlayerNames(prefix, limit)`
- `SurfContentCreatorApi.liveTag(uuid)` / `liveTag(uuid, space)`
- `ClanView.renderClanTag()` / `renderClanTag(minSize)`
- `Currency.format(amount)` / `format(amount, color)` (for `BigDecimal` and `Double`)

`HistoryFilter.empty()` now uses the default limit of 100 entries (3.3: 50), like every other
filter.

Enums the core returns (`SurfServerState`, `PlatformState`, `TransactionState`, ...) and sealed
results may grow in minor releases: give every `when` over them an `else` branch.

## Players: history and playtime

- New: `HistoryCapability.hasPlayedBefore()` (whether the network knows the uuid) and
  `lastServerName()` / `lastServer()` (current server, or the server the player left from; the
  latter as `KnownSurfServer`).
- New: `NameHistory.latest` and `name in nameHistory` (ignoring case).
- `PlaytimeCapability.totalPlaytime()`, `playtimeOnServer(...)` and `playtimeInCategory(...)`
  return `kotlin.time.Duration` instead of seconds as `Long`
  (`player.totalPlaytime().inWholeSeconds` gives the old value). `SurfPlaytimeApi` keeps its
  seconds-based functions.
- `SurfPlayer` stays a value class (see `docs/api-conventions.md`); its KDoc now says when it is
  boxed and that it is meant for Kotlin, not Java.

## Queue positions are 1-based

`SurfQueue.getPosition(uuid)` and `QueueCapability.queuePosition(serverName)` return the 1-based
position (1 = next to be sent), like `getAllUuidsWithPosition` always did and like players see it.
3.3 returned the 0-based Redis rank: remove a `+ 1` you added for display.
