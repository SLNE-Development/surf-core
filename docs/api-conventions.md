# API conventions

Every feature of surf-core exposes its public API in exactly the same shape. When you add or
change a feature, follow these rules; reviewers reject anything that deviates.

## 1. One entry point per feature: `Surf<Feature>Api`

Network-wide operations (everything that is not about one specific player) live in a single
interface in `dev.slne.surf.core.api.<feature>`:

```kotlin
private val instance = requiredService<SurfClanApi>()

interface SurfClanApi {
    suspend fun findClanByTag(tag: String): Clan?
    fun registerListener(listener: ClanListener)

    companion object : SurfClanApi by instance {
        val INSTANCE: SurfClanApi get() = instance
    }
}
```

- The file contains the private `instance` lookup, the interface and the companion — nothing else.
- Callers write `SurfClanApi.findClanByTag(...)`; `SurfClanApi.INSTANCE` is only for passing the
  API around.
- There are no additional services (`ClanMemberService`, `FriendsPlayerManager`, ...), no
  top-level `val`s holding instances and no static helpers on domain types (`Clan.byTag(...)`)
  that duplicate the entry point.

| Feature        | Entry point             | Player capability          |
|----------------|-------------------------|----------------------------|
| chat           | `SurfChatApi`           | `ChatCapability`           |
| clan           | `SurfClanApi`           | `ClanCapability`           |
| connection     | `SurfConnectionApi`     | `ConnectionCapability`     |
| contentcreator | `SurfContentCreatorApi` | `ContentCreatorCapability` |
| friends        | `SurfFriendsApi`        | `FriendsCapability`        |
| minimap        | `SurfMinimapApi`        | `MinimapCapability`        |
| nametag        | `SurfNametagApi`        | `NametagCapability`        |
| playtime       | `SurfPlaytimeApi`       | `PlaytimeCapability`       |
| profile        | `SurfProfileApi`        | `ProfileCapability`        |
| queue          | `SurfQueueApi`          | `QueueCapability`          |
| settings       | `SurfSettingsApi`       | `SettingsCapability`       |
| tab            | `SurfTabApi`            | `TabCapability`            |
| transaction    | `SurfTransactionApi`    | `TransactionCapability`    |
| vanish         | `SurfVanishApi`         | `VanishCapability`         |
| i18n           | `SurfTranslationsApi`   | — (texts are per receiver) |

**i18n** has no capability: a text depends on the receiver's language, not on a player's data,
and is rendered for an `Audience`, a `UUID` or a language (`SurfTranslationsApi`, also
`SurfCoreApi.translate` / `sendTranslated` / `language` / `registerTranslations` as shortcuts).

## 2. One capability per feature for a player: `<Feature>Capability`

Everything a single player can do or has in a feature lives in `<Feature>Capability` in the same
package:

```kotlin
interface ClanCapability {
    val uuid: UUID

    suspend fun clan(): Clan? = SurfClanApi.findClanByPlayer(uuid)
    suspend fun clanInvites(): List<ClanInvite> = SurfClanApi.findInvitesOf(uuid)
}
```

- The only abstract member is `val uuid: UUID`. Every other member has a default implementation
  that delegates to the feature's entry point, so the capability needs no implementation of its
  own.
- `SurfPlayer` implements every capability, so member names must be unique across all
  `<Feature>Capability` interfaces. Name members after the feature when a name could clash
  (`clanInvites()`, not `invites()`; `playtimeSession()`, not `session()`).
- Player-specific functions on the entry point take the player's `UUID` as first parameter;
  `<Feature>Capability` is the convenient way to call them.
- Feature-specific "player" types that only exist to hold per-player functions
  (`FriendsPlayer`, `ClanPlayer`, ...) are removed from the API; their members move to
  `<Feature>Capability`. Real domain objects (`Clan`, `FriendRequest`, `SurfQueue`) stay.

## 3. One player type: `SurfPlayer`

```kotlin
val player = SurfCoreApi.player(uuid)   // or SurfPlayer(uuid)
player.isOnline
player.clan()
player.sendFriendRequest(other.uuid)
player.isVanished
```

`SurfPlayer` (`dev.slne.surf.core.api.player`) is a value class around the player's `UUID` that
implements every `<Feature>Capability` plus `PresenceCapability` (online state, non-suspending)
and `HistoryCapability` (stored records, suspending). It is cheap to create, never cached, and the
same type for online and offline players; its data always comes from the capabilities, never from
fields. `SurfCoreApi` is the entry point of the core itself and also lists every feature entry
point (`SurfCoreApi.clans`, `SurfCoreApi.tab`, …).

`SurfPlayer` implements every capability on every platform. A capability (or entry point) of a
feature the running platform does not provide, or that is switched off on this server, throws
`FeatureDisabledException` (never an `Error` such as `ServiceConfigurationError`), so callers can
check `SurfFeatures.isEnabled` or catch it. The README's feature table lists the platforms.

## 4. Common rules

- Players are identified by `UUID`; the API never exposes platform types (Bukkit `Player`,
  Minestom `Player`, Velocity `Player`). Platform conveniences live in the runtime modules.
- `suspend` means the call may go over the network (microservice, Redis). Non-suspending members
  answer from local state.
- Expected failures are sealed result types, never exceptions or `null` with hidden meaning.
- Events extend surf-api `SurfEvent` (`SurfSyncEvent`/`SurfAsyncEvent`) and live in
  `api.<feature>.event`; this includes the network-wide events (`api.player.event`,
  `api.server.event`), which the core relays from Redis to the local surf-api bus. There is no
  second event system and plugins cannot fire core events.
- Listeners are `fun interface`s.
- No nested classes except the variants of a sealed type and companions.

## 5. Implementation side (core-client and runtime modules)

- `Surf<Feature>ApiImpl` in `core.client.<feature>.api`, registered with
  `@AutoService(Surf<Feature>Api::class)` — either in core-client or, if it needs platform types,
  in the runtime module.
- Platform hooks a feature needs from Paper/Minestom/Velocity form one interface
  `<Feature>Platform` in `core.client.<feature>.platform`, implemented once per runtime module
  with `@AutoService`. That is the only other place AutoService is used.
- Lifecycle (load, enable, disable) is driven by the runtime feature objects
  (`PaperFeature`, `MinestomFeature`, `VelocityFeature`). There are no
  `<Feature>Instance` / `Client<Feature>Instance` / `<Feature>Loader` singletons looked up through
  `requiredService`.
- Implementations are `object`s or classes referenced directly; `requiredService` is used only
  for the API entry points and the `<Feature>Platform` interfaces.

## 6. Command arguments of the platform APIs

`surf-core-api-paper`, `-velocity` and `-minestom` each offer `PlayerArgument`,
`OfflinePlayerArgument`, `SurfServerArgument`, `SurfBackendServerArgument`,
`SurfProxyServerArgument` and `PermissionSurfServerArgument`, with the `CommandTree`,
`Argument<*>` and `CommandAPICommand` extensions of the same name. What they suggest and accept
lives once in `api/common` (`CommandArgumentLookups`, internal); the platform classes only bind it
to their CommandAPI flavour.

| Point | Paper | Velocity | Minestom |
| --- | --- | --- | --- |
| Suggestions (all arguments) | yes | yes | yes |
| `PermissionSurfServerArgument` | yes | yes | yes |
| `OfflinePlayerArgument` value | `Deferred<SurfPlayer?>`, started at parse time on `Dispatchers.IO` | same | same |
| `SurfBackendServerArgument` value | `SurfServer` | `CommonSurfServer` (always a backend; kept for binary compatibility) | `SurfServer` |
| `viewerOf` parameter of the player arguments | no | no | yes (Minestom has no common permission model for senders) |
| Classes | `final` | `open` (kept for compatibility) | `final` |

The value type of the Velocity backend argument, the `open` modifier and the file names
(`PermissionCommonSurfServerArgument.kt`, `SurfCommonServerArgument.kt`) are left as they are
until the next major version, because changing them breaks compiled plugins.
