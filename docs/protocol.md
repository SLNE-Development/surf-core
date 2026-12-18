# Wire protocol

surf-core talks over two connections, both named `surf-core` (one of each per process: every
plugin and the microservice):

- **RabbitMQ RPC** between the client plugins (Paper, Minestom, Velocity) and the single
  microservice. Every service is an `@RpcService` interface in
  `core.common.<feature>.rpc`, implemented by an `object` in `microservice.<feature>.rpc` and
  registered by the feature's `<Feature>MicroserviceModule`; clients use the lazies in
  `core.client.<feature>.rpc/RpcServices.kt`. Requests time out after the configured
  `requestTimeoutSeconds` (default 60 s); chat history lookups additionally give up after 10 s.
  Commands wait at most 10 s (`INTERACTIVE_RPC_TIMEOUT`, core-client `command/ServiceCalls.kt`)
  and then fail with the translated `common.command.service-unavailable` message;
  the 60 s request timeout stays for background work such as playtime saves.
- **Redis** (surf-redis) between the client plugins: events and requests for live cross-server
  messaging, synchronized structures and caches. The microservice connects to the same Redis
  (`SURF_REDIS_*`) only to publish the change bus `surf-core:changes`
  ([change-events.md](change-events.md)) after edits made through RPC, and reads the monitoring
  targets from it ([monitoring.md](monitoring.md)); it subscribes to no feature events.

## Wire compatibility

The wire protocol must support independently deployed microservices and client plugins.

### Required compatibility direction

A newer microservice must remain compatible with older client plugins, including Paper, Minestom
and Velocity clients. Older microservices are not required to support newer clients: deploy the
microservice first, then upgrade clients independently.

Client-to-client communication through Redis must remain compatible in both directions during
mixed-version deployments.

### Protocol evolution

- Prefer additive changes to RPC contracts and serialized payloads.
- Preserve existing RPC service identifiers, method identifiers, message identities and serialization names.
- Preserve existing RPC methods and request/response contracts, introducing new methods or versioned contracts when necessary.
- New serialized fields must have backward-compatible defaults so that payloads produced by older clients remain readable. Ensure older readers can actually ignore new fields; do not assume all serializers behave like CBOR with `ignoreUnknownKeys`.
- Do not remove, rename or change the serialized type or meaning of existing fields without maintaining compatible decoding and encoding.
- Do not introduce enum values or polymorphic variants into responses or events sent to older consumers unless they can safely handle them.
- Preserve existing serialization formats, including UUID representations, discriminators and custom serializers.
- Treat Redis keys, channels, stream formats, cached payloads and synchronized data structures as protocol contracts.
- Use explicit compatibility adapters, legacy handlers, versioned messages or capability negotiation when additive changes are insufficient.
- Do not require Redis to be flushed or all clients to restart simultaneously as part of a normal compatible upgrade.

### Protocol versioning

A protocol version increase is not a substitute for backward compatibility. Compatible additions
do not require a breaking protocol version increase. When protocol versions or capabilities differ,
distinguish supported version differences from genuine incompatibility.

Currently, clients check `CoreInfoRpcService.protocolVersion()` (core-common `protocol`),
which returns the microservice's `CoreProtocol.VERSION`, and report a mismatch to GlitchTip
while continuing to run. When evolving version negotiation, do not treat a supported version
difference as an incompatibility or reject an otherwise compatible old client.

Maintain legacy protocol support unless its removal has been explicitly approved under the
[compatibility-first policy](../AGENTS.md#compatibility-first-policy).

### Verification

For protocol changes, verify at least:

- Older clients communicating with the new microservice.
- New clients communicating with the new microservice.
- Mixed-version clients exchanging Redis messages and shared data.
- Previously serialized payloads being decoded by the new implementation.
- Responses produced by the new microservice being readable by older clients.

Even a maintainer's explicit request for a breaking wire change must be challenged. Investigate
compatible alternatives first and obtain renewed, specific approval after presenting the analysis
required by the compatibility-first policy.

### External consumers

In addition to the compatibility guarantees above, the following externally consumed formats
must remain stable:

| Format                                                       | Consumer     |
|--------------------------------------------------------------|--------------|
| Redis stream `surf-discord:discord-roles:whitelisted-roles`  | surf-discord |
| Redis request `DiscordMemberShipRequest` (class name)        | surf-discord |
| Redis pub/sub channel `surf-core:changes`                    | web interfaces that edit config or translations |
| Postgres table `public.account`                              | website      |

## Conventions

**RPC methods** use one verb per kind of operation:

| Verb       | Meaning                                                                 |
|------------|-------------------------------------------------------------------------|
| `find*`    | read; returns `null` / an empty collection if nothing matches           |
| `create*`  | insert                                                                  |
| `update*`  | change an existing row                                                  |
| `save*`    | insert or replace                                                       |
| `delete*`  | remove                                                                  |

Domain verbs are kept where they describe a state transition (`acceptInvite`,
`answerFriendRequest`, `revokeFriendRequest`, `calculateStreak`). Expected failures are sealed
results; a `Boolean` is only returned where it has one documented meaning ("did it exist").
A client never calls an RPC method in a loop; batch methods exist instead
(`createSettings`, `updateLoginStreaks`).

**Redis keys** of every raw Redisson structure, cache and sync structure are
`surf-core:<feature>:<name>` (`coreRedisKey(feature, name)` in core-common), in kebab-case
and without version suffixes. Events and requests are `@Serializable` classes in
`core.client.<feature>.redis`; their names are their channel identity.

surf-redis stores its sync structures (sync list, set, map, value) under keys of its own, which a
caller cannot change: the id is given as `surf-core:<feature>:<name>` like every other key, and
surf-redis turns it into `surf-redis:sync:<list|set|map|value>:<id with ':' replaced by '_'>:<part>`
(parts `stream`, `version` and, for maps, `snapshot`). The sync map
`surf-core:vanish:vanished-players`, for example, lives in
`surf-redis:sync:map:surf-core_vanish_vanished-players:stream`/`:version`. The tables below name
the ids.

**UUIDs, timestamps and components** have two serialized forms, and both are on the wire today:

| Declared as                          | Serializer                                  | On Redis (JSON)               |
|--------------------------------------|---------------------------------------------|-------------------------------|
| `@Contextual UUID`                   | surf-redis's contextual `JavaUUIDStringSerializer` | `"8f0e…-…"` (string)    |
| `SerializableUUID` (surf-api)        | fixed `JavaUUIDSerializer`                  | `[-113, 14, …]` (16 numbers)  |

Rule for new types: anything that goes over **Redis** (events, requests, sync structures) declares
`@Contextual UUID` (and `@Contextual` for `OffsetDateTime` and `Component`), so a reader outside
surf-core (`redis-cli`, a web interface) sees readable values; **RPC** payloads (CBOR) use
`SerializableUUID`. Existing Redis types still mix both (for example `PlayerSession` in
`surf-core:player:players` and the friends and settings events use `SerializableUUID`, the transfer
and chat requests `@Contextual`). Changing a field's form changes its wire format: old and new
servers read the same structures, so preserve existing encodings or provide a compatible
migration using the wire compatibility policy above.

## player, history, server, transfer (the core)

RPC (`core.common.player.rpc`, microservice `microservice.player`, tables in schema
`SURF_CORE_SCHEMA_CORE`, default `surf-core`):

| Service             | Method                                   | Meaning                                                              |
|---------------------|------------------------------------------|----------------------------------------------------------------------|
| `PlayerRpcService`  | `findByUuid`, `findByName`               | the `PlayerRecord` (name, first/last seen, latest server/proxy)      |
|                     | `findKnownNames`                         | last known name of every player (suggestion cache, every 5 min)      |
|                     | `recordJoin(PlayerJoin)`                 | network join: upserts `surf_players`, adds name/IP/skin history entries that changed |
|                     | `recordLeave(uuid, server, proxy)`       | network leave: last seen, latest server/proxy                        |
| `HistoryRpcService` | `findNameHistory`, `findIpHistory`, `findTextureHistory` | the histories                                       |

Redis:

| Kind     | Id                                       | Content                                                                 |
|----------|------------------------------------------|-------------------------------------------------------------------------|
| sync map | `surf-core:player:players`               | uuid → `PlayerSession` of every online player (written by the proxy, or by a standalone Paper server) |
| sync map | `surf-core:server:backend-registry`      | name → `ServerRegistration(server: SurfServer, heartbeatAt)` (before 4.0: `surf-core:server:servers`) |
| sync map | `surf-core:server:proxy-registry`        | name → `ProxyRegistration(proxy: SurfProxyServer, heartbeatAt)` (before 4.0: `surf-core:server:proxies`) |
| map cache| `surf-core:player:transfer-tokens`       | Velocity: hash of a proxy transfer's one-time token, 30 s per entry    |
| map cache| `surf-core:player:transfer-last-server`  | Velocity: backend of a player in a proxy transfer, 30 s per entry      |
| sync map | `surf-core:player:authentication`        | Velocity, legacy (v3.0.9 and older): token hash of a proxy transfer; still written and read for mixed versions; removal requires approval under the compatibility-first policy |
| sync map | `surf-core:player:last-server`            | Velocity, legacy (v3.0.9 and older): backend of a player in a proxy transfer; same compatibility requirements as above |
| bucket   | `surf-core:player:login-lock:<uuid>`     | Velocity: serializes the logins of one account across proxies, 5 s     |
| set cache| `surf-core:transfer:transferring-uuids`  | players in a proxy transfer, 15 s                                       |

RPC `ServerCatalogRpcService` (`core.common.server.rpc`, microservice `microservice.server`, table
`"surf-core".server_catalog`): `saveServer(name, displayName, category, proxy)` (on start and every
10 minutes, also maps the server's legacy playtime rows), `findServer(name)`, `findServers()`: the
persistent identity of every server that ever registered (`SurfCoreApi.knownServer`). The
identity of a server is its `name`; the `uuid` of `config.yml` is regenerated when the file is
lost and is not used as a key.

Events/requests: the presence events `PlayerNetworkJoinRedisEvent`, `PlayerNetworkQuitRedisEvent`
and `PlayerServerSwitchRedisEvent` (core-common `player.redis`, published by
`PlayerSessionLifecycle` after the session change was stored, carrying the session id and the
groups of the servers; `NetworkEventRelay` turns them into the surf-api events of
`api.player.event` on every node), `ServerLifecycleRedisEvent` (launcher-api, phase
`STARTING`/`ONLINE`/`STOPPING`; turned into the events of `api.server.event`),
`SurfPlayerMessageRedisEvent` (`SurfPlayer.sendText` to a player who is not connected to the sending process; a local player gets the text directly), `SendPlayerToServerRequest` /
`SendPlayerToProxyRequest` (transfers), `ShutdownServerRequest`, `ExecuteCommandServerRequest`,
`DuplicateLoginGuard.EvictRequest` (Velocity: the proxy owning an account's session drops that
connection when the account logs in through another proxy).

`ShutdownServerRequest` and `ExecuteCommandServerRequest` run as the console of the target, so
they carry a `RemoteSignature(issuedAt, nonce, mac)`: HMAC-SHA256 with the shared secret
`SURF_CORE_REMOTE_COMMAND_SECRET` over the kind (`shutdown` / `execute-command`), the target
(`server:<name>` or `proxy:<name>`, the identity the receivers route on), the payload (the command line, or the plain text of the shutdown reason), `issuedAt` and
`nonce` (each length-prefixed). The target rejects (and logs) requests without a valid signature,
older or newer than 30 s, or with a nonce it already accepted (`RemoteRequestAuth` in
core-common). Without the secret nothing is sent or accepted.

Registry lifecycle, the same on Paper, Minestom and Velocity (`ServerLifecycle` in core-client):
a server or proxy enters `surf-core:server:backend-registry` / `:proxy-registry` as `STARTING`
right after Redis is connected (still while loading, so plugins loading after surf-core find it), becomes
`RUNNING` only after its *last* feature is enabled, and on shutdown publishes the stopping event,
sets `STOPPING` and removes itself, each write awaited for at most 3 s before Redis closes. The
start and online announcements (`ServerLifecycleRedisEvent` `STARTING`/`ONLINE`) are published by
the server itself unless the surf-core launcher started it (system property `LAUNCHED_BY_CORE`),
which publishes them instead. If surf-core fails to start, Paper and Velocity shut down (they must not take
players without it); Minestom closes what it opened and leaves the decision to surf-api.

Liveness (`ServerLiveness`, `ServerHeartbeat`, `RegistryReaper`): every node rewrites its whole
entry every 5 s with `heartbeatAt` (epoch ms of its own clock; hosts must be time-synchronised),
which also restores an entry Redis lost. Readers ignore entries whose heartbeat is older than 30 s
(server lists, `/hub`, `getServerWithLeastPlayers`, proxy redistribution); after 90 s every node
removes the entry and closes the sessions owned by that node (`currentProxyName`, or
`currentServerName` for a standalone server) through `PlayerSessionLifecycle.disconnect`, whose
compare-and-set lets exactly one node record and announce each leave. A node that has no entry at
all counts as gone once this node has missed it for 90 s. A node that sees no other node alive reaps nothing (its
clock or its registry copy is more likely wrong); in a two-node network the leftovers of a dead
node therefore wait for its restart. On start a proxy closes the sessions a
previous run under its name left; the proxy's minute sync writes sessions of its connected players
again if the store lost them and closes untracked sessions older than 30 s.
surf-core does not support being disabled and enabled again in the same process (`/reload`,
plugin managers): its connections and stores are closed for good on disable.

## chat

RPC:

- `ChatFunctionalityRpcService`
  - `findFunctionalities(serverName): Functionalities` - creates the defaults for unknown servers
  - `findAllFunctionalities(): Map<String, Functionalities>`
  - `saveFunctionalities(serverName, functionalities)` - upsert keyed by the server name
- `ChatHistoryRpcService`
  - `createHistoryEntry(entry)`
  - `findHistoryEntries(filter): List<HistoryEntry>` - newest first
  - `updateHistoryEntryDeleted(messageUuid, deletedBy, deletionReason, deletedAt)`
- `ChatIgnoreRpcService`
  - `createIgnore(playerUuid, targetUuid): Boolean` - `false` if already ignored or if
    the target never joined the network; otherwise also deletes the pending friend requests between
    both players
  - `deleteIgnore(playerUuid, targetUuid): Boolean` - `false` if not ignored
  - `findIgnoreList(playerUuid): List<IgnoreListEntry>`
  - `isIgnoring(playerUuid, targetUuid): Boolean` - asked by the sender's server before a direct
    message to a receiver on another server (whose ignore list it has not cached); a receiver on
    the same server is checked in the local cache
- `ChatModerationRpcService`
  - `createModerationLog(messageData, classification)`

Redis:

| Kind     | Name                                                                               | Purpose                                                                                       |
|----------|------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------|
| map      | `surf-core:chat:reply-targets`                                                    | last direct message partner per player for `/reply`, 15 min TTL per entry                      |
| sync set | `surf-core:chat:spies`                                                            | `SpyEntry(spy, observed)`: `/surfcore chat spy` network-wide; a spy's entries are removed when the spy leaves the network (`FriendConnectionRedisEvent` with `online = false`) or runs `/surfcore chat spy clear` |
| event    | `PrivateMessageSpyRedisEvent(messageData, spies)`                                   | a delivered direct message (not blocked by a pre processor) for the spies of its sender or receiver; every server shows it to the spies it hosts |
| event    | `TeamChatRedisEvent(messageData, senderName, senderPrefix)`                         | a team chat message; every server shows it to its team members, each in their own language |
| event    | `MessageDeletedRedisEvent(messageData, senderName, deleterName?)`                   | a chat message was deleted (by `deleterName`, or automatically when `null`); every server tells its team members |
| event    | `AiModerationNoticeRedisEvent(messageData, action)`                                 | AI moderation flag; every server renders the notice for its team itself, so the delete button's click callback is registered where it is clicked |
| event    | `DeleteRemoteMessageRedisEvent(messageSignature)`                                   | deletes a signed chat message on every server; every chat deletion goes through it            |
| request  | `SendDirectMessageRedisRequest` -> `SendDirectMessageHandledRedisResponse`         | delivers a direct message on the server hosting the receiver                                  |
| request  | `SendSignedMessageRedisRequest(sender, senderName, target, message, requiredSetting?)` -> `SendSignedMessageHandledRedisResponse` | shows a signed message on the server hosting the target; with `requiredSetting` (a boolean setting name, e.g. `clan:chat-messages` for clan chat) that server answers but does not show it if the target turned the setting off |

The chat events (and the network quit of `FriendConnectionRedisEvent`, to end spying) are handled
once for all platforms by `ChatRedisListener` (core-client); the two requests need platform types
and are handled by the Paper and Minestom chat features.

## clan

RPC:

- `ClanRpcService` (`update*`/`delete*` return `false` if the clan does not exist)
  - `createClan(name, tag, owner, tagForegroundColor, tagBackgroundColor, tagShadowColor, description, discordInvite): ClanCreationResult`
  - `deleteClan(clanId): Boolean`
  - `findClansByMemberCount(): List<ClanImpl>` - without members (their `members` is empty and
    `activeMemberCount` is 0), ordered by active members, most first; clients keep the list for 30 s
  - `findClanById(clanId)`, `findClanByMember(memberUuid)`, `findClanByTag(tag)`,
    `findClanByUuid(clanUuid)`: `ClanImpl?`
  - `findClanTagsByPrefix(prefix, limit): List<String>` - uppercase, alphabetical; a blank prefix
    returns the first `limit` tags of all clans (suggestions before anything was typed)
  - `updateClanDescription(clanId, description): Boolean`
  - `updateClanDiscordInvite(clanId, discordInvite): Boolean`
  - `updateClanTagColor(clanId, foreground, background, shadow): Boolean`
- `ClanInviteRpcService`
  - `acceptInvite(inviteId, invitee): ClanInviteAcceptance` -
    `Accepted(clan)` / `AlreadyInClan` / `InviteNotFound`; the joined clan is returned directly.
    The invite row is locked while the membership is inserted with `ON CONFLICT DO NOTHING`, so
    concurrent accepts end in `AlreadyInClan`/`InviteNotFound` instead of an exception; the member's
    `added_by` is the inviter stored in the invite
  - `createInvite(clanId, invitee, invitedBy): ClanInviteResult` - the client checks the
    invitee's setting `clan:invites` (`InvitationsDisabled`) before calling; the microservice
    answers `InvitationsDisabled` as well when the invitee ignores the inviter
  - `deleteInvite(clanId, invitee): Boolean`
  - `findPendingInvitesOfClan(clanId): Set<ClanInviteImpl>`
  - `findPendingInvitesOfPlayer(invitee): List<ClanInviteImpl>`
  - `findPendingInvite(invitee, clanName): ClanInviteImpl?`
- `ClanMemberRpcService`
  - `createMember(clanId, player, role, invitedBy): ClanMemberAddResult`
  - `deleteMember(clanId, player): Boolean`
  - `updateMemberRole(memberId, role): Boolean`

Redis:

| Kind            | Name                        | Purpose                                                                    |
|-----------------|-----------------------------|----------------------------------------------------------------------------|
| set cache       | `surf-core:clan:clans`    | `ClanImpl` by id, indexed by tag, uuid and member uuids; 15 min            |
| event           | `ClanChangedRedisEvent(players)` | published after a clan was created, deleted, gained or lost a member (also by accepting an invite) or changed its tag colour; `players` are all affected players, removed and former members included. Every server forgets that they were clanless and re-renders their nametag and tab entry |

Writes invalidate the affected cache entries. Memberships (`findClanMember`) are read from the clan
in this cache, so every server reads joins, leaves, kicks, role changes and deletions at once; the
nametag and tab list follow through `ClanChangedRedisEvent`. A player found in no clan is
remembered per server for at most a minute (forgotten at once by that event), so clanless players
cost no RPC per render. The `SurfClanApi` listeners stay local to the server that made the change.
The table `clan.clan_players` (column `accepts_clan_invites`) is no longer written; it is only read
at startup to carry the legacy opt-outs over into the `clan:invites` setting.

## connection

RPC: `ConnectionRpcService` (reads and writes `public.account`)

- `findDiscordConnection(minecraftUuid): DiscordConnection?`
- `findDiscordAccountId(minecraftUuid): Long?` - only the id, without the name lookup (used by
  the `discord-link` join gate)
- `findTwitchConnection(minecraftUuid): TwitchConnection?`
- `deleteMinecraftLink(minecraftUuid): UnlinkResult` - `NotLinked` / `Unlinked(discordId)`

`public.account` (Auth.js): every row is `("userId", provider, "providerAccountId")`; the rows of
one website user share `"userId"` (any text, not necessarily a uuid). The `minecraft` row holds the
player's uuid (matched with or without dashes, in either case), the `discord` and `twitch` rows hold
the **numeric** account id of that platform; the name is fetched from Discord (display name) /
ivr.fi (the Twitch **login**, shown as the channel name) by that id, cached 30 min; when
the lookup fails the answer carries the id itself and nothing is cached. A non-numeric id is ignored with a
warning in the microservice log. Nothing is cached between the database and the clients: every
lookup reads the table. The microservice never creates or alters the table; if it does not exist
at startup, every player counts as not linked (logged once at startup).

The content creator feature reads a player's Twitch link when they join a server and keeps it for
that session; a link made while the player is online is picked up on their next server join, or at
once by `/surfcore contentcreator debug live|offline`, which reads it again for a player that has
none cached. It looks streams up and watches channels by the numeric Twitch user id of the link
(Helix `getStreams` by user id, twitch4j's stream event listener by id), so neither a failed name
lookup nor a renamed channel breaks the live detection; the name is only displayed. Without
`SURF_CORE_CONTENTCREATOR_TWITCH_CLIENT_ID`/`_SECRET` the Twitch client is not started at all.

Redis:

| Kind   | Name                                          | Purpose                                                                                     |
|--------|-----------------------------------------------|---------------------------------------------------------------------------------------------|
| stream | `surf-discord:discord-roles:whitelisted-roles` | **external**, read by surf-discord: field `request`, JSON `{"action":"ADD"/"REMOVE","userId":<long>}`, max length 10 000 |

## friends

RPC: `FriendsRpcService`. Clients check the preconditions against the synchronized lists (asking
Redis when the local view lacks the entry, since the event about a request can arrive before the
list change) and commit a new request or friendship to Redis before publishing its event. The
microservice checks the preconditions again in one transaction per call (two servers acting at
once can both pass the client check), plus ignores, the target's setting `friend:requests` (read
in-process from the settings tables) and cooldowns, and answers every expected failure with a
sealed result. A client that gets "not found" back removes the stale entry from its list.

- `findAllFriendRequests(): List<FriendRequest>`
- `findAllFriendships(): List<Friendship>` - stored once per direction
- `createFriendRequest(senderUuid, targetUuid, privileges): FriendRequestCreateResult` - checked in
  the order `AlreadyFriends`, `AlreadyReceivedFriendRequest`, `Blocked` (the target
  never joined the network, or an ignore), `RequestsDisabled`
  (`friend:requests` off), `OnCooldown`, `AlreadySentFriendRequest` (insert with
  `ON CONFLICT DO NOTHING`); sender and target must differ.
  `FriendRequestPrivileges(ignoreExempt, cooldownBypass)` is set by the client from the sender's
  permissions (`surf.core.chat.ignore.exempt`: the target ignoring the sender does not block;
  `surf.core.friends.cooldown.bypass`: no cooldown); the microservice trusts it
- `deleteFriendRequestCooldowns(senderUuid, targetUuid?): Int` - the sender's cooldowns, only the
  one towards `targetUuid` if given (`/surfcore friends cooldown clear`)
- `revokeFriendRequest(senderUuid, targetUuid): FriendRequestRemoveResult` - `Success` /
  `NotSentFriendRequest`
- `answerFriendRequest(senderUuid, targetUuid, state): FriendRequestAnswer` - `Accepted(friendships)`
  with both stored directions (clients add exactly these to the sync list, timestamps included; a
  request in the other direction is removed too) / `Declined` / `NotFound` (nothing changed: the
  request was already answered or withdrawn)
- `deleteFriendship(senderUuid, targetUuid): FriendshipRemoveResult` - both directions; `Success` /
  `NotFriends`

Redis:

| Kind      | Name                                          | Purpose                                                                                       |
|-----------|-----------------------------------------------|-----------------------------------------------------------------------------------------------|
| sync list | `surf-core:friends:requests`                | every pending `FriendRequest`                                                                 |
| sync list | `surf-core:friends:friendships`             | every `Friendship`                                                                            |
| lock      | `surf-core:friends:reload-lock`             | serializes the reconciliation of both lists with the microservice that every server does on startup (no lease: Redisson's watchdog holds it while the server lives). The lists are never cleared: entries the database no longer has are removed, rows older than 30 s missing from the list are added |
| event     | `FriendsRedisEvent(action, executorUuid, targetUuid)` | `REQUEST_SENT`, `REQUEST_REVOKED`, `REQUEST_ACCEPTED`, `REQUEST_DECLINED`, `FRIENDSHIP_REMOVED`; the servers hosting either player notify them |
| event     | `FriendConnectionRedisEvent(playerUuid, online, serverName?)` | published by the Velocity core feature (also with friends switched off on the proxy, the chat needs it) on a network join (first server connection, `serverName` = that server) and a network quit; server switches publish nothing. Every server notifies the friends it hosts; the server named `serverName` also greets the player |

Whether the target of `REQUEST_SENT` is notified is decided by the server hosting the target,
the only one that has the target's settings cached. Likewise every server applies the friend
notification and sound settings (`friend:notifications`, `friend:sounds`) of the friends it hosts.

## playtime

RPC: `PlaytimeRpcService`. Clients track running sessions and persist them through `saveSession`.

- `saveSession(session): Boolean` - sessions shorter than one minute are not stored
- `saveSessions(sessions): Int` - the same for the periodic flush of a server, one call per 500
  running sessions instead of one per session
- `findSessions(playerUuid): Set<PlaytimeSession>`
- `findPlaytimeSeconds(playerUuid, server?, category?, excludedSessionId?): Long` - summed by
  the database; the caller adds its running session and excludes its stored save
- `findPlaytimePerPlayer(filter): Map<UUID, Long>`
- `createMissingPayoutMarks(playerUuid, server, initialMarks): Map<PlaytimePayoutKind, Long>` -
  the paid-out marks of a joining player (playtime on that server in seconds up to which each
  payout kind was paid); kinds without a stored mark get the given initial one (the last interval
  boundary already passed, so nothing is paid retroactively)
- `claimPayout(playerUuid, server, kind, boundarySeconds): Boolean` - moves the mark to the
  boundary in one conditional update; only a caller that moved it pays out, so a rejoin or a
  second server cannot pay the same interval again. The client claims before depositing and
  never in the per-second tick (see `PayCheckService`)
- `findStreak(playerUuid): PlaytimeStreak?`
- `calculateStreak(playerUuid): Int` - the current streak as of today (`0` once expired), not
  stored
- `updateLoginStreak(playerUuid): LoginStreakUpdate` - `Created` / `Updated`; the whole
  login streak update of a join (load, pauses, calculate, store) in one call. The microservice
  decides the day (`SURF_CORE_PLAYTIME_ZONE`, default `Europe/Berlin`); a day before the stored
  last login leaves the streak unchanged
- `updateLoginStreaks(playerUuids): Map<UUID, LoginStreakUpdate>` - the same for every player
  playing on a server, sent every 5 minutes so a player online across midnight keeps the streak
- `recalculateStreak(playerUuid): PlaytimeStreak?`, `recalculateAllStreaks(): Int`
- `findStreakPauses()`, `createStreakPause(startDate, endDate)`, `deleteStreakPause(pauseId): Boolean`

Redis: none.

## queue

No RPC. The queues live in Redis, one set of keys per target server:

| Kind              | Name                                                    | Purpose                                         |
|-------------------|---------------------------------------------------------|-------------------------------------------------|
| scored sorted set | `surf-core:queue:servers:<server>:entries`            | queued players by priority score                |
| map               | `surf-core:queue:servers:<server>:meta`               | `QueueEntry` per queued player                  |
| map               | `surf-core:queue:servers:<server>:last-seen`          | when a queued player was last seen disconnecting (a hint: the cleanup keeps players who are online) |
| map               | `surf-core:queue:servers:<server>:retry-count`        | failed transfer attempts per player             |
| bucket            | `surf-core:queue:servers:<server>:paused`             | whether the queue is paused                     |
| bucket            | `surf-core:queue:servers:<server>:epoch-ms`           | creation time; its existence marks a queue, discovered by key scan every 30 s (an empty queue of a server the registry does not know is skipped, so nodes stop ticking it; the key itself stays) |
| semaphore         | `surf-core:queue:servers:<server>:transfer-semaphore` | one transfer at a time                          |
| semaphore         | `surf-core:queue:servers:<server>:cleanup-semaphore`  | one cleanup at a time                           |
| map cache         | `surf-core:queue:reconnects`                          | server a disconnected player is re-queued for, with per-entry TTL (Velocity) |

## settings

RPC: `SettingsRpcService`

- `findAllSettings(): List<Setting>`
- `createSettings(defaultValues: Map<String, String>): List<Setting>` - registers several
  settings in one transaction and replaces the default of existing ones (logged when it changes);
  every platform registers its built-in settings with one call. Clients send only the settings
  whose default is new to them, so a default changed in the code reaches the database
- `findPlayerSettings(playerUuid): Map<String, String>` - every value the player saved (setting
  name to value), also one equal to the default; settings without a saved value are missing
- `savePlayerSetting(playerUuid, settingName, value)`
- `savePlayerSettings(playerUuid, values: Map<String, String>)` - several values in one
  transaction (the settings menu saves all its changes with one call)

Player settings are cached per server (and on the proxy) for the players online there; values of
players not cached on a server (`getCachedValueOrLoad`) are loaded with `findPlayerSettings`
without being cached. A joining player's values are loaded in the background and retried with a
growing delay while they are online (the proxy lets the login wait at most 3 s for them); until
they are loaded, reads answer with the defaults and `/settings toggle` and the menu refuse to save.
Values are stored first and cached afterwards, so a failed save changes no cache. The microservice
reads `friend:requests` directly from its tables.

| Kind  | Name                                                         | Purpose                                                                                     |
|-------|--------------------------------------------------------------|---------------------------------------------------------------------------------------------|
| event | `PlayerSettingChangedRedisEvent(playerUuid, settingName, value)` | published after every stored value; every server and proxy that has the player's settings cached updates its cache |
| event | `SettingsRegisteredRedisEvent(settingNames)` | published after `createSettings` registered new settings or new defaults; every server and proxy reloads its registry |

The listener (`SettingsRedisListener`) is subscribed by `SurfCoreClient.load` on every platform.

## tab

No RPC.

| Kind  | Name                                     | Purpose                                                   |
|-------|------------------------------------------|-----------------------------------------------------------|
| event | `TabEntryUpdateRedisEvent(toUpdateUuid)` | every server re-renders the tab entry of that player       |

## vanish

No RPC.

| Kind     | Name                                    | Purpose                                                                                     |
|----------|-----------------------------------------|---------------------------------------------------------------------------------------------|
| sync map | `surf-core:vanish:vanished-players`   | vanished player UUID → vanish priority (`Int`); kept across server switches on purpose      |

The map is created on every platform by `SurfCoreClient.load` (`VanishedPlayers` in
core-client) and only changed by the Paper vanish feature: it stores a player when they vanish
and removes them when they reappear. The value is the player's highest
`surf.core.vanish.priority.<n>` (0 without any), refreshed when a vanished player joins a Paper
server. It replaces the former sync set of the same name, so every server of the network must run
the same version.

Who sees a vanished player is decided by one rule, `VanishSight.canSee` in core-client: the
player themself, holders of `surf.core.vanish.bypass`, the console, and viewers whose own
priority (highest `surf.core.vanish.priority.<n>`, 0 with `surf.core.team.vanish`, none
otherwise) is at least the stored priority. It applies on every platform to in-game visibility,
tab list, nametags, maps, command suggestions and name lookups (`PlayerVisibility`), entity
selectors of the Paper commands, `/network lastseen`, death messages, the friend list, friend
online/offline notices and the friend count in the join greeting. Minestom and Velocity read the
viewer's permission nodes from LuckPerms.

Paper hides players with `hidePlayer`, a vanished player who joins inside the join event (before
Paper announces them). Minestom has no such call: its `vanish` feature (`MinestomVanishVisibility`)
decides while a player is configured, gives every player a viewable rule and drops the player info
packets (tab list entries) about players hidden from the receiving viewer; it re-evaluates on every
change of the sync map and on LuckPerms changes of a player on the server.

## config, i18n, commandcontrol (stored in the microservice, announced on the change bus)

All three are read from the microservice at start and reloaded when the change bus
(`surf-core:changes`, plain Redis pub/sub with a JSON payload, [change-events.md](change-events.md))
announces an edit. Tables in surf-core's schema (`SURF_CORE_SCHEMA_CORE`, default `surf-core`).

| Feature | RPC service | Methods | Table |
|---|---|---|---|
| config ([config-store.md](config-store.md)) | `ConfigRpcService` | `entriesFor(server, category)`, `entriesOf(feature)`, `seedDefaults`, `set`, `setAll`, `reset` | `config_entries` |
| i18n ([translations.md](translations.md)) | `TranslationsRpcService` | `findAllTranslations`, `findTranslations(language, keys)`, `setTranslation`, `seedDefaults(namespace, texts)`, `announceReload` | `translations` |
| commandcontrol ([commandcontrol.md](commandcontrol.md)) | `CommandControlRpcService` | `groupsFor(server, category)`, `allGroups`, `setGroup`, `deleteGroup`, `migrateLegacy`, `announceReload` | `command_control_groups` |

## deathmessages

| Service | Methods | Table |
|---|---|---|
| `DeathRpcService` | `saveDeath`, `findLastDeath`, `findHistory`, `findDeath`, `findRecent`, `deleteDeath` | `death_deaths` in `SURF_CORE_SCHEMA_DEATHMESSAGES` (default `surf-death-messages`) |

Before 3.0 the Paper plugin opened its own database connection; now only the microservice does.

## transaction

Tables in `SURF_CORE_SCHEMA_TRANSACTION` (default `surf-transaction`, the schema of the former
surf-transaction microservice; surf-web reads it too): `accounts`, `account_members`, `currencies`,
`transactions`, `transaction_data`.

| Kind | Name | Purpose |
|---|---|---|
| RPC | `TransactionRpcService` | `createTransaction`, `createTransfer`, `balance`, `externalDeposit` (idempotent per reference), the pending reservations (`beginTransaction`, commit, rollback, …) |
| RPC | `AccountRpcService` | accounts and members (`findOrCreateDefault`, `findById`, `create`, `delete`, `addMember`, `removeMember`, …) |
| RPC | `CurrencyRpcService` | `findAllAndCreateDefault`, `create`, `makeDefault`, `setEnabled`, `setTransferable` |
| Redis event | `BalanceChangedEvent` | invalidates the balance cache of the given accounts on every server |
| Redis event | `CurrencyCreatedEvent`, `ChangedDefaultCurrencyEvent`, `CurrencyEnabledChangedEvent`, `CurrencyTransferableChangedEvent` | keep every server's currency registry current |
| Redis event | `PaymentReceivedEvent`, `AdminTransactionEvent` | notify the receiving player on whichever server they are |
| Redis cache | `coreRedisKey("transaction", "default-account")` | player UUID → default account, 10 minutes |

The microservice expires overdue pending reservations every 90 seconds. The Redis events moved
from `dev.slne.surf.transaction.paper.redis.events.*` to
`dev.slne.surf.core.core.client.transaction.redis.events.*`.

## join, maintenance, discord-link

See [join-requirements.md](join-requirements.md) for the flow.

| Kind | Name | Purpose |
|---|---|---|
| request | `BackendJoinCheck.Request` / `.Response` (core-common `join`) | the proxy asks the target backend whether a player may join (with the player's language) |
| sync value | `maintenance:global` | network-wide maintenance state (Velocity), 365 days TTL |
| sync set | `maintenance:servers` | backends in maintenance (Velocity), 365 days TTL |
| sync value | `maintenance:initialized` | the maintenance state exists in Redis (tells a flush apart from "no server in maintenance"), 365 days TTL |
| sync map | `maintenance:countdowns` | running countdowns, `*` (network) or server → start and due time, 365 days TTL |
| events | `MaintenanceKickRedisEvent`, `MaintenanceServerKickRedisEvent`, `MaintenanceMessageRedisEvent` | kicks and cancelled countdowns across proxies (countdown messages: only from older proxies) |
| request | `DiscordMemberShipRequest` / `DiscordMemberShipResponse` (core-common `discordlink`) | **external**, answered by surf-discord, which identifies it by class name: the package must stay `dev.slne.surf.core.core.common.discordlink` |

The maintenance keys predate the `surf-core:<feature>:<name>` scheme and keep their names. Each
proxy writes the state to its local `maintenance/config.yml` on every change and on shutdown and
seeds Redis from it only when Redis lost the state (flush, no persistence).

## Features without protocol

contentcreator (uses `ConnectionRpcService` through `SurfConnectionApi`), minimap, nametag,
profile and shrieker (tables only) have no RPC services, Redis keys or events of their own.
