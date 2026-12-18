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
| player         | `SurfPresenceApi`       | `PresenceCapability`       |
| player         | `SurfHistoryApi`        | `HistoryCapability`        |
| join           | `JoinRequirements`      | — (gates of this server)   |
| bitmap         | `BitmapProvider`        | — (rendering helpers)      |

**player** has two entry points: `SurfPresenceApi` (online state, non-suspending) and
`SurfHistoryApi` (stored records, suspending); both are implemented by every `SurfPlayer`.
**join** and **bitmap** are older shapes (an `object` with functions) that predate this rule.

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
    suspend fun clanInvites(): List<ClanInvite> = SurfClanApi.findClanInvites(uuid)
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
- Listeners are `fun interface`s (unless they need a property such as `PreChatProcessor.order`).
  Their KDoc says on which thread or dispatcher they are called, whether they may block or
  suspend, in which order they run and what an exception does.
- Everything a plugin registers can be unregistered: `register…` returns a `SurfRegistration`
  (or there is a symmetric `unregister…`). No global `var` a plugin assigns.
- Members that only surf-core itself may call are `@InternalSurfCoreApi` (a compile error for
  other plugins) or live outside the API modules.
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

## 7. API evolution

The API modules are compiled with `explicitApi()`, and their public ABI is recorded in
`api/<module>/api/*.api`. `./gradlew build` runs `checkKotlinAbi` and fails when the ABI differs
from the dump. After an intended change run `./gradlew updateKotlinAbi`, commit the new dump and
list the change in the migration notes (`docs/api-migration-3.4.md` for 3.4). Rules that keep the
dump stable:

- **Interfaces for what surf-core creates.** Types the core creates and plugins only read
  (servers, clans, transactions) are interfaces marked `@ApiStatus.NonExtendable`, implemented in
  core-common/core-client. New members are added with a default implementation. `data class` is
  only used for values a plugin creates itself (`JoinDenial`, `UpdateCondition`) and for the
  variants of a sealed result with one or two fields; new information is a new variant, never a
  new constructor parameter (`copy`, `componentN` and the constructor are ABI).
- **No mutable state behind value semantics.** A type with a `var` is not a `data class`;
  `equals`/`hashCode` use the identity (an id, a name) and never a field that changes. Fields only
  surf-core changes have an `@InternalSurfCoreApi` setter.
- **No default arguments in interface methods.** A default creates a `$default` bridge that
  changes with every added parameter. Offer an overload with the short signature instead
  (`knownPlayerNames(prefix)` next to `knownPlayerNames(prefix, limit)`), or a request object for
  long parameter lists. No `vararg` before other parameters.
- **Enums and sealed results grow.** A new state or result variant may come in any minor release;
  consumers write an `else` branch. Results document every variant.
- **The wire format is not API.** `@Serializable` on an API type (`PlaytimeSession`,
  `HistoryFilter`, the friend and transaction results) is surf-core's transport format; its
  serial form may change between releases. Persist ids (a player's UUID, a server's name), not
  serialized API objects. `SurfPlayer` serializes as its UUID and stays that way. New API types do
  not get `@Serializable`; the transport form lives in core-common (as `SurfServerData` does for
  `SurfServer`).
- **stdlib collections, immutable snapshots.** Return `List`/`Set`/`Map`, documented as immutable
  snapshots; fastutil types in older signatures are kept until their next breaking change.
- **Names.** Short names without `get` (`server(name)`, `servers()`, `currentServer()`); renamed
  members stay as `@Deprecated(ReplaceWith(...))` (see "Backward compatibility").

### `SurfPlayer` is a value class

`SurfPlayer` stays a `@JvmInline value class` for all of 3.x. Turning it into an interface later
would change the JVM signature of every function that takes or returns it, so the decision is
fixed now: the API is for Kotlin (functions with `SurfPlayer` have mangled JVM names and cannot be
called from Java). Because every capability member is a member of `SurfPlayer`, it wins over a
plugin's extension function of the same name without a compiler error. Capability members are
therefore named after their feature (`clanInvites()`, `playtimeSession()`,
`transactionAccounts()` style), and plugins should name their own `SurfPlayer` extensions after
their plugin.

### Open design points (not in 3.4)

The API audit (API-04 … API-27) proposed more than 3.4 contains. What is decided but not yet done:

- **Remaining read models as interfaces (API-04, API-07).** Friend requests and friendships, the
  name/IP/texture histories, `HistoryEntry`, `IgnoreListEntry`, `MessageData`, `KnownSurfServer`,
  `DiscordConnection`/`TwitchConnection` and `Setting` are still `data class`es, most of them
  `@Serializable` for RPC. Each becomes an interface with a core-common DTO the next time its
  feature changes; until then the "wire format is not API" rule applies.
- **Transaction requests (API-09).** `deposit`, `withdraw` and the pending variants have
  `vararg additionalData` in the middle of defaulted parameters. They get a request object
  (`TransactionRequest` with a builder) together with the next change of the transaction API;
  the transaction cluster owns that API.
- **Results instead of `Boolean` (API-14).** `Clan.delete()`, `Clan.revokeInvite`,
  `Clan.removeMember`, `ClanInvite.revoke()`, `ClanMember.changeRole` and
  `SurfQueue.enqueue/dequeue` answer `Boolean`; `SurfTransactionApi.balance` throws
  `CurrencyDisabledException`. They become small sealed results when their features are next
  changed.
- **fastutil and package names (API-15).** `ObjectSet`/`ObjectList`/`Object2LongMap` in the
  playtime, chat and queue signatures, the packages `clan.clan`, `nametag.nametag` and
  `connection.impl` stay until the next major version (renaming them breaks every import).
- **Server index (API-22).** `players`/`playerCount` scan the session map (O(online players));
  a per-server index in the session service would make them O(1).
- **Server operations (API-23).** A network broadcast (`SurfCoreApi.broadcast(text,
  permission)`, per category and per server) needs a new Redis event and a delivery listener on
  every platform; `sendAll(from, to)` should return counts of `SurfConnectResult`s.
  `shutdown`/`executeCommand` stay internal (security relevant) or go into a separate
  `SurfServerAdminApi` behind `@InternalSurfCoreApi`.
- **More player actions (API-24, API-25).** `sendOrQueue(server)` (connect, or enqueue with the
  position as `SurfConnectResult` variant), `disconnect(reason)` with a result, a forwarding
  `audience()` for titles, action bars and sounds instead of making `SurfPlayer` an `Audience`.
- **Offline players (API-26).** Name history lookups by time (`at(time)`) need the first use of a
  name, which the history does not store; LuckPerms meta stays out of `api/common`.
- **Playtime queries (API-27).** A `since` parameter on the capability sums and `topServers(limit,
  since)` need new RPC queries in the microservice (server-side aggregation).

## 8. Backward compatibility

Backward compatibility is mandatory for all published API modules under `api/`:

- `surf-core-api-common`
- `surf-core-api-paper`
- `surf-core-api-velocity`
- `surf-core-api-minestom`

Existing consumer source code must continue to compile against newer API versions, and plugins
compiled against older versions must continue to run without recompilation or source modifications.

Preserve all three forms of compatibility:

- **Source compatibility:** Existing Kotlin and Java source code must continue to compile.
- **Binary compatibility:** Previously compiled consumers must continue to link and execute against newer artifacts.
- **Behavioral compatibility:** Existing API contracts and documented behavior must remain intact.

### Evolving public APIs

- Prefer additive changes over modifications to existing declarations.
- Do not remove, rename or relocate published declarations without preserving compatible entry points.
- Deprecate obsolete declarations using `@Deprecated`, including a meaningful message and `ReplaceWith` where applicable.
- Keep deprecated declarations functional by delegating to their replacements.
- Use `DeprecationLevel.HIDDEN`, synthetic compatibility shims or explicit bridge methods when obsolete signatures should no longer be exposed to new callers, but only where hiding them does not violate source compatibility (or has been separately approved).
- When adding optional parameters to published final functions or constructors, prefer Kotlin's [`@IntroducedAt`](https://kotlinlang.org/api/core/kotlin-stdlib/kotlin/-introduced-at/) with the actual artifact version in which the parameter was introduced, where supported and applicable.
- `@IntroducedAt` cannot be used on non-final methods, including abstract or interface methods. Where it cannot be used, preserve existing signatures through explicit overloads or compatibility bridges.
- Do not rely on default arguments or `@JvmOverloads` alone to preserve Kotlin binary compatibility. Verify old JVM descriptors, including generated default-argument methods.
- Do not change existing parameter names, parameter types, return types, visibility, receiver types or JVM signatures without preserving compatibility.
- Do not change existing default argument values in a behaviorally incompatible way.
- When evolving interfaces, account for existing third-party implementations. Do not introduce new abstract members that existing implementations cannot satisfy.
- Treat changes to data classes, value classes, sealed hierarchies, enums, public inline functions and generated JVM methods with particular care.
- Avoid introducing overloads that make previously valid calls ambiguous.

### Internal implementations

The API compatibility requirements do not apply to internal implementation classes in `core/`
or implementation modules under `runtime/`. Internal code may be renamed, removed, reorganized
or replaced without deprecation periods or compatibility shims.

However, internal declarations that participate in the wire protocol must still follow the
[wire compatibility policy](protocol.md#wire-compatibility).

### Verification

For changes affecting public APIs:

- Inspect the impact on existing Kotlin and Java consumers.
- Use ABI validation and compatibility checks where available.
- Verify that previously compiled consumers continue to work against the new implementation.
- Do not accept incompatible ABI changes merely to make validation pass.
- Add regression tests for compatibility-sensitive changes where appropriate.

The [compatibility-first policy](../AGENTS.md#compatibility-first-policy) applies even when a
maintainer explicitly requests a breaking change. Investigate compatible alternatives first and
obtain renewed, specific approval only after presenting the analysis. A version increment,
including a major version increment, does not by itself authorize a breaking change. This policy
takes precedence over API-shape conventions when evolving already published declarations.
