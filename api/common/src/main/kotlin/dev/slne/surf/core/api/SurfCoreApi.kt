package dev.slne.surf.core.api

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.chat.SurfChatApi
import dev.slne.surf.core.api.clan.SurfClanApi
import dev.slne.surf.core.api.connection.SurfConnectionApi
import dev.slne.surf.core.api.contentcreator.SurfContentCreatorApi
import dev.slne.surf.core.api.friends.SurfFriendsApi
import dev.slne.surf.core.api.i18n.SurfTranslationsApi
import dev.slne.surf.core.api.i18n.TranslationRegistration
import dev.slne.surf.core.api.minimap.SurfMinimapApi
import dev.slne.surf.core.api.nametag.SurfNametagApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.playtime.SurfPlaytimeApi
import dev.slne.surf.core.api.profile.SurfProfileApi
import dev.slne.surf.core.api.queue.SurfQueueApi
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.KnownSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.tab.SurfTabApi
import dev.slne.surf.core.api.transaction.SurfTransactionApi
import dev.slne.surf.core.api.vanish.SurfVanishApi
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

private val api = requiredService<SurfCoreApi>()

/**
 * Single entry point of surf-core: players, servers and every feature API.
 *
 * Players are [SurfPlayer] values, online or offline alike; see [player] and [onlinePlayers].
 *
 * Network events (a player joining, leaving or switching servers, a server starting or stopping)
 * are surf-api events in `dev.slne.surf.core.api.player.event` and
 * `dev.slne.surf.core.api.server.event`: listen to them with surf-api's `SurfEventBus`.
 */
public interface SurfCoreApi {

    // ---- Players ----------------------------------------------------------------------------

    /** The player with the given [uuid], online or not. Free: nothing is looked up until asked. */
    public fun player(uuid: UUID): SurfPlayer = SurfPlayer(uuid)

    /**
     * The player called [name] (ignoring case): an online player first, then the network's player
     * records (the last name each player joined with), then Mojang. `null` if nobody knows the name.
     */
    public suspend fun player(name: String): SurfPlayer?

    /** The player called [name] (ignoring case) if they are online in the network right now. */
    public fun onlinePlayer(name: String): SurfPlayer?

    /** Every player online in the network, vanished ones included. */
    public fun onlinePlayers(): List<SurfPlayer>

    /** The players online in the network that [viewer] may see (vanished players are left out). */
    public fun onlinePlayers(viewer: PlayerViewer): List<SurfPlayer> = onlinePlayers().filter { canSee(viewer, it) }

    /**
     * Whether [viewer] may learn that [player] is online: always, unless [player] is vanished and
     * [viewer] is neither the player, nor has the bypass, nor a high enough vanish priority.
     */
    public fun canSee(viewer: PlayerViewer, player: SurfPlayer): Boolean

    /**
     * Names of known players (online or not) starting with [prefix] (ignoring case), at most
     * [limit]: for suggestions. Read from a cache refreshed every few minutes, never suspends.
     */
    public fun knownPlayerNames(prefix: String, limit: Int): List<String>

    /** [knownPlayerNames] without a limit. */
    public fun knownPlayerNames(prefix: String): List<String> = knownPlayerNames(prefix, Int.MAX_VALUE)

    // ---- Servers ----------------------------------------------------------------------------

    /** The name of this server or proxy: `serverName` in its `config.yml`, its stable identity. */
    public fun currentServerName(): String

    /** The group (category) of this server or proxy. */
    public fun currentServerCategory(): String

    /** The display name of this server or proxy. */
    public fun currentServerDisplayName(): String

    /**
     * This backend server. Works while Redis lost the registry (the own entry is kept locally).
     *
     * @throws IllegalStateException on a proxy, or before surf-core registered this server
     * @see currentServerOrNull
     */
    public fun currentServer(): SurfServer = currentServerOrNull()
        ?: throw IllegalStateException("${currentServerName()} is no registered backend server (proxy, or surf-core not started)")

    /** This backend server, `null` on a proxy and before surf-core registered this server. */
    public fun currentServerOrNull(): SurfServer?

    /**
     * This proxy.
     *
     * @throws IllegalStateException on a backend server, or before surf-core registered this proxy
     * @see currentProxyOrNull
     */
    public fun currentProxy(): SurfProxyServer = currentProxyOrNull()
        ?: throw IllegalStateException("${currentServerName()} is no registered proxy (backend server, or surf-core not started)")

    /** This proxy, `null` on a backend server and before surf-core registered this proxy. */
    public fun currentProxyOrNull(): SurfProxyServer?

    /**
     * This server or proxy.
     *
     * @throws IllegalStateException before surf-core registered it
     */
    public fun currentCommonServer(): CommonSurfServer = currentServerOrNull() ?: currentProxyOrNull()
        ?: throw IllegalStateException("${currentServerName()} is not registered yet")

    // Every lookup below answers only for servers that are running now: a server or proxy that
    // stopped, or crashed and missed its heartbeats for 30 s, is not in the registry. Known servers
    // that are not running are answered by knownServer / knownServers. Collections are immutable
    // snapshots; the servers in them are snapshots as described on CommonSurfServer.

    /** The running backend server called [name], `null` if none. */
    public fun server(name: String): SurfServer?

    /** The running proxy called [name], `null` if none. */
    public fun proxy(name: String): SurfProxyServer?

    /** The running backend server or proxy called [name], `null` if none. */
    public fun commonServer(name: String): CommonSurfServer? = server(name) ?: proxy(name)

    /** The running backend server or proxy whose config id is [uuid], `null` if none. Prefer names. */
    public fun commonServer(uuid: UUID): CommonSurfServer?

    /** Every running backend server. */
    public fun servers(): Set<SurfServer>

    /** Every running proxy. */
    public fun proxies(): Set<SurfProxyServer>

    /** Every running backend server and proxy. */
    public fun commonServers(): Set<CommonSurfServer> = servers() + proxies()

    /** The running backend servers of the group [category] (any state). */
    public fun serversIn(category: String): Set<SurfServer>

    /** The running proxies of the group [category] (any state). */
    public fun proxiesIn(category: String): Set<SurfProxyServer>

    /** The `RUNNING` server of [category] with the fewest players, `null` if none is running. */
    public fun serverWithLeastPlayers(category: String): SurfServer?

    @Deprecated("Renamed", ReplaceWith("currentServerName()"))
    public fun getCurrentServerName(): String = currentServerName()

    @Deprecated("Renamed", ReplaceWith("currentServerCategory()"))
    public fun getCurrentServerCategory(): String = currentServerCategory()

    @Deprecated("Renamed", ReplaceWith("currentServerDisplayName()"))
    public fun getCurrentServerDisplayName(): String = currentServerDisplayName()

    @Deprecated("Renamed", ReplaceWith("currentServer()"))
    public fun getCurrentServer(): SurfServer = currentServer()

    @Deprecated("Renamed", ReplaceWith("currentProxy()"))
    public fun getCurrentProxy(): SurfProxyServer = currentProxy()

    @Deprecated("Renamed", ReplaceWith("server(name)"))
    public fun getServerByName(name: String): SurfServer? = server(name)

    @Deprecated("Renamed", ReplaceWith("commonServer(name)"))
    public fun getCommonServerByName(name: String): CommonSurfServer? = commonServer(name)

    @Deprecated("Renamed; returns a Set", ReplaceWith("serversIn(category)"))
    public fun getServerByCategory(category: String): ObjectSet<SurfServer> = ObjectOpenHashSet(serversIn(category))

    @Deprecated("Renamed", ReplaceWith("serverWithLeastPlayers(category)"))
    public fun getServerWithLeastPlayers(category: String): SurfServer? = serverWithLeastPlayers(category)

    @Deprecated("Renamed", ReplaceWith("proxy(name)"))
    public fun getProxyServerByName(name: String): SurfProxyServer? = proxy(name)

    @Deprecated("Renamed; returns a Set", ReplaceWith("servers()"))
    public fun getServers(): ObjectSet<SurfServer> = ObjectOpenHashSet(servers())

    @Deprecated("Renamed; returns a Set", ReplaceWith("proxies()"))
    public fun getProxies(): ObjectSet<SurfProxyServer> = ObjectOpenHashSet(proxies())

    @Deprecated("Renamed; returns a Set", ReplaceWith("commonServers()"))
    public fun getCommonServers(): ObjectSet<CommonSurfServer> = ObjectOpenHashSet(commonServers())

    /**
     * The server or proxy called [name] from the persistent server catalog, whether it runs or
     * not; `null` if no server of that name ever registered (since 3.1). Asks the microservice.
     */
    public suspend fun knownServer(name: String): KnownSurfServer?

    /** Every server and proxy of the persistent server catalog, running or not. */
    public suspend fun knownServers(): List<KnownSurfServer>

    /**
     * Whether this server runs without a proxy in front (`standalone: true` in surf-core-paper's
     * `config.yml`). Network actions that need the proxy (server switch, transfer, `/send`) are
     * refused on a standalone server.
     */
    public val isStandalone: Boolean get() = false

    // ---- Texts ------------------------------------------------------------------------------

    /**
     * The text [key] rendered in the language of [audience] with [placeholders]: a surf-core key
     * (e.g. `common.command.player-not-found`) or one a plugin registered with
     * [registerTranslations]; the key itself where no text exists. Shortcut for
     * [SurfTranslationsApi.translate], which also has variants for a language or a player's UUID.
     */
    public fun translate(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>): Component =
        translations.translate(audience, key, *placeholders)

    /** Sends [key] rendered in the language of [audience], see [translate]. */
    public fun sendTranslated(audience: Audience, key: String, vararg placeholders: Pair<String, Any?>): Unit =
        translations.sendTranslated(audience, key, *placeholders)

    /** The language (`de`, `en`) of [audience], see [SurfTranslationsApi.language]. */
    public fun language(audience: Audience): String = translations.language(audience)

    /**
     * Registers a plugin's texts `i18n/<namespace>/<language>.yml` from [classLoader], see
     * [SurfTranslationsApi.registerTranslations].
     */
    public fun registerTranslations(namespace: String, classLoader: ClassLoader): TranslationRegistration =
        translations.registerTranslations(namespace, classLoader)

    public companion object : SurfCoreApi by api {
        public val INSTANCE: SurfCoreApi get() = api

        /** Per-player settings such as chat pings or direct messages (Paper, Minestom and Velocity). */
        public val settings: SurfSettingsApi get() = SurfSettingsApi.INSTANCE

        /** The profile menu of players (Paper and Minestom). */
        public val profile: SurfProfileApi get() = SurfProfileApi.INSTANCE

        /** The queues of players waiting to join a server, one per server. */
        public val queue: SurfQueueApi get() = SurfQueueApi.INSTANCE

        /** Chat processing, message history and ignore lists. */
        public val chat: SurfChatApi get() = SurfChatApi.INSTANCE

        /** Playtime sessions, totals and afk state of players (Paper and Minestom). */
        public val playtime: SurfPlaytimeApi get() = SurfPlaytimeApi.INSTANCE

        /** Tab list placeholders and entry updates. */
        public val tab: SurfTabApi get() = SurfTabApi.INSTANCE

        /** Friendships and friend requests. */
        public val friends: SurfFriendsApi get() = SurfFriendsApi.INSTANCE

        /** Player nametags above the head. */
        public val nametags: SurfNametagApi get() = SurfNametagApi.INSTANCE

        /** Content creators and their live state (e.g. Twitch). */
        public val contentCreators: SurfContentCreatorApi get() = SurfContentCreatorApi.INSTANCE

        /** Linked Discord/Twitch accounts of players. */
        public val connections: SurfConnectionApi get() = SurfConnectionApi.INSTANCE

        /** Clans and their members and invites. */
        public val clans: SurfClanApi get() = SurfClanApi.INSTANCE

        /** Vanished players in the network. */
        public val vanish: SurfVanishApi get() = SurfVanishApi.INSTANCE

        /** Level IDs the minimap mods (Xaero, JourneyMap, VoxelMap) see (Paper and Minestom). */
        public val minimap: SurfMinimapApi get() = SurfMinimapApi.INSTANCE

        /** The texts of surf-core and of plugins, in each player's language (Paper, Minestom and Velocity). */
        public val translations: SurfTranslationsApi get() = SurfTranslationsApi.INSTANCE

        /** Currencies, accounts, balances and transactions. */
        public val transactions: SurfTransactionApi get() = SurfTransactionApi.INSTANCE
    }
}
