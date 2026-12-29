package dev.slne.surf.core.core.client.config

import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import dev.slne.surf.monitoring.metrics.timed
import dev.slne.surf.api.core.config.manager.SpongeConfigManager
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.change.ChangeTypes
import dev.slne.surf.core.core.common.change.ChangeSubscription
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.config.ConfigTree
import dev.slne.surf.core.core.common.config.FEATURE_SWITCHES
import dev.slne.surf.core.core.common.config.rpc.ConfigRpcService
import dev.slne.surf.core.core.common.util.rethrowIfCancelled
import dev.slne.surf.core.core.client.feature.FeatureSwitches
import dev.slne.surf.monitoring.error.SurfErrorReporter
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.moveTo
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * The client side of the config store (plan §9): every feature's config lives in the database of
 * the microservice (`config_entries`), with `global`, `category:<c>` and `server:<s>` scopes.
 *
 * - [start] (by the platform plugin, after RabbitMQ is connected and before features are
 *   decided) loads every entry that applies to this server over RPC and keeps a copy in
 *   `cache/config.json`; when the microservice cannot be reached the server starts from that copy.
 * - Features call [register] in their load phase with their config class (the Configurate data
 *   class with defaults they always had). Defaults are seeded into the store; a legacy config file
 *   is migrated once.
 * - A `config` change message ([ChangeTypes.CONFIG]) for this server makes the store reload the
 *   feature's entries and update every [StoredConfig] of it at runtime.
 * - Change messages are "at most once" (pub/sub), so a background loop heals what the bus missed:
 *   after a start from the cache it retries the full load every [RETRY_INTERVAL] until the
 *   microservice answers (then seeds, migrates legacy files and re-applies every config), and
 *   afterwards compares the whole state every [RESYNC_INTERVAL] and re-applies the features that
 *   differ. [resyncAfterConnect] does the same once the change bus is connected, for messages sent
 *   between the first load and the subscription.
 * - [stop] (by `SurfCoreClient.disable`) ends the loop and the subscriptions.
 */
object ConfigStore {
    private val log = logger()
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("surf-core-config") + SurfErrorReporter.coroutineHandler("config"))
    private val mutex = Mutex()

    /**
     * One per feature: a reload loads and applies under it, so of two changes in quick succession
     * the one that loads later (and so sees the newer state) is also applied later.
     */
    private val reloadLocks = ConcurrentHashMap<String, Mutex>()

    /** How long start-up waits for the microservice before falling back to the cache. */
    val STARTUP_TIMEOUT: Duration = 10.seconds

    /** How often a server that started without the microservice retries the full load. */
    val RETRY_INTERVAL: Duration = 30.seconds

    /** How often a running server compares its entries with the store (heals missed changes). */
    val RESYNC_INTERVAL: Duration = 60.seconds

    private val rpc by lazy { SurfCoreClient.rabbitApi.createRpcService<ConfigRpcService>().timed() }

    /** Replaces the RPC service in tests; reset by [resetForTests]. */
    internal var rpcOverride: ConfigRpcService? = null
    private val service get() = rpcOverride ?: rpc

    private val configs = CopyOnWriteArrayList<StoredConfig<*>>()
    private val subscriptions = CopyOnWriteArrayList<ChangeSubscription>()

    /** Legacy files used locally while the store was unreachable; migrated once it answers. */
    private val pendingMigrations = CopyOnWriteArrayList<suspend () -> Unit>()
    private var syncJob: Job? = null

    @Volatile
    private var currentIdentity: ConfigIdentity? = null

    /** This server's identity, see [start]. */
    val identity: ConfigIdentity
        get() = currentIdentity ?: error("ConfigStore.start has not been called yet")
    private lateinit var dataPath: Path

    /** Every entry that applies to this server, as last loaded. */
    @Volatile
    var entries: List<ConfigEntry> = emptyList()
        private set

    /**
     * Whether [entries] is the complete state loaded from the microservice (`false`: from the
     * cache file or nothing, possibly with single features reloaded since). Only a full load sets
     * it; the retry loop runs until it is `true`.
     */
    @Volatile
    var online: Boolean = false
        private set

    val started get() = currentIdentity != null

    /** The plugin folder the store keeps its cache in. */
    val dataDirectory: Path get() = dataPath

    private val cacheFile get() = dataPath.resolve("cache").resolve("config.json")
    internal val effectiveDirectory get() = dataPath.resolve("cache").resolve("effective")

    /**
     * Loads the entries of this server. Must be called once by the platform plugin before any
     * feature registers its config. Never throws because the microservice is unreachable.
     */
    suspend fun start(identity: ConfigIdentity, pluginDataPath: Path, timeout: Duration = STARTUP_TIMEOUT) {
        stop()
        this.currentIdentity = identity
        this.dataPath = pluginDataPath
        subscriptions += Changes.subscribe(ChangeTypes.CONFIG) { change ->
            val scope = change.string("scope") ?: return@subscribe
            val feature = change.string("feature") ?: return@subscribe
            if (identity.applies(scope)) reloadFeature(feature)
        }
        subscriptions += Changes.subscribe(ChangeTypes.FEATURES) { change ->
            val scope = change.string("scope") ?: return@subscribe
            if (identity.applies(scope)) {
                reloadFeature(FEATURE_SWITCHES)
                log.atInfo().log("Feature switches changed (%s); they take effect on the next restart", change)
            }
        }

        if (!loadFromMicroservice(timeout)) loadFromCache()
        syncJob = scope.launch { syncLoop() }
    }

    /**
     * Ends the background loop and the change subscriptions. Registered configs keep their
     * current value. Called by `SurfCoreClient.disable`; [start] may be called again afterwards
     * (tests).
     */
    fun stop() {
        syncJob?.cancel()
        syncJob = null
        subscriptions.forEach { it.unsubscribe() }
        subscriptions.clear()
    }

    /** Forgets everything [start] and [register] set up, for tests that share this object. */
    internal fun resetForTests() {
        stop()
        configs.clear()
        pendingMigrations.clear()
        entries = emptyList()
        online = false
        currentIdentity = null
        rpcOverride = null
    }

    private suspend fun loadFromMicroservice(timeout: Duration): Boolean = try {
        val loaded = withTimeout(timeout) { service.entriesFor(identity.server, identity.category) }
        mutex.withLock {
            entries = loaded
            online = true
            writeCache()
        }
        log.atInfo().log("Loaded %d config entries from the microservice", loaded.size)
        true
    } catch (e: Exception) {
        rethrowIfCancelled(e)
        log.atWarning().log("Config store not reachable (%s)", e.toString())
        false
    }

    private fun loadFromCache() {
        val file = cacheFile
        if (!file.exists()) {
            log.atWarning().log("No config cache at %s either, starting with the defaults of every feature", file)
            return
        }
        try {
            val cache = json.decodeFromString(CacheFile.serializer(), file.readText())
            entries = cache.entries.filter { identity.applies(it.scope) }
            log.atWarning().log("Starting from the config cache of %s (%d entries)", java.time.Instant.ofEpochMilli(cache.savedAt), entries.size)
        } catch (e: Exception) {
            log.atSevere().withCause(e).log("Config cache %s is unreadable, starting with defaults", file)
        }
    }

    private suspend fun syncLoop() {
        while (currentCoroutineContext().isActive) {
            delay(if (online) RESYNC_INTERVAL else RETRY_INTERVAL)
            syncOnce()
        }
    }

    /**
     * One round of the background loop: the full load (and everything a start with the
     * microservice would have done) while [online] is `false`, otherwise a comparison with the
     * store. Visible for tests.
     */
    internal suspend fun syncOnce() {
        if (!online) {
            if (loadFromMicroservice(STARTUP_TIMEOUT)) cameOnline()
        } else {
            resync()
        }
    }

    /**
     * Called once the change bus listens: whatever changed since the first load was published
     * before this server subscribed, so compare (or retry the full load) right away.
     */
    fun resyncAfterConnect() {
        if (!started) return
        scope.launch { syncOnce() }
    }

    /** The microservice answered for the first time after a start without it. */
    private suspend fun cameOnline() {
        log.atInfo().log("Config store reachable again; applying the stored configs")
        for (config in configs) seed(config)
        val migrations = pendingMigrations.toList()
        pendingMigrations.clear()
        for (migration in migrations) migration()
        for (config in configs) config.apply(entries, identity.scopes)
        FeatureSwitches.recheck()
    }

    /** Re-applies every feature whose entries differ from the store's (missed change messages). */
    private suspend fun resync() {
        val loaded = try {
            withTimeout(STARTUP_TIMEOUT) { service.entriesFor(identity.server, identity.category) }
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            log.atFine().log("Config resync skipped, store not reachable (%s)", e.toString())
            return
        }
        val changed = mutex.withLock {
            val changed = changedFeatures(entries, loaded)
            if (changed.isNotEmpty()) {
                entries = loaded
                writeCache()
            }
            changed
        }
        if (changed.isEmpty()) return
        log.atInfo().log("Config of %s was out of date (missed change message); reloaded", changed)
        for (feature in changed) {
            for (config in configsOf(feature)) config.apply(entries, identity.scopes)
            FeatureMetrics.configReloaded(feature)
        }
        if (FEATURE_SWITCHES in changed) FeatureSwitches.recheck()
    }

    /** The features whose entries differ between [old] and [new] (ignoring order). */
    internal fun changedFeatures(old: List<ConfigEntry>, new: List<ConfigEntry>): Set<String> {
        fun byFeature(list: List<ConfigEntry>) =
            list.groupBy { it.feature }.mapValues { (_, entries) -> entries.map { Triple(it.scope, it.key, it.value) }.toSet() }
        val before = byFeature(old)
        val after = byFeature(new)
        return (before.keys + after.keys).filterTo(sortedSetOf()) { before[it] != after[it] }
    }

    private fun writeCache() {
        try {
            cacheFile.parent.createDirectories()
            cacheFile.writeText(
                json.encodeToString(
                    CacheFile.serializer(),
                    CacheFile(identity.server, identity.category, System.currentTimeMillis(), entries)
                )
            )
        } catch (e: Exception) {
            log.atWarning().withCause(e).log("Could not write the config cache %s", cacheFile)
        }
    }

    /**
     * Registers the config class [type] of [feature] (under the top-level key [section] when a
     * feature has several config classes) and returns it with its current value.
     *
     * The class's defaults are seeded into the store (never overwriting edited entries). When
     * [legacyFile] (the feature's former YAML config) exists, its values that differ from the
     * defaults are migrated into the store once and the file is renamed to `<name>.migrated`;
     * while the microservice is unreachable they are only used locally.
     */
    suspend fun <T : Any> register(
        feature: String,
        type: Class<T>,
        section: String? = null,
        legacyFile: Path? = null,
    ): StoredConfig<T> {
        check(started) { "ConfigStore.start has not been called yet" }
        val name = if (section == null) feature else "$feature.$section"
        val config = StoredConfig(feature, section, ConfigCodec(type, effectiveDirectory, name))
        configs += config

        if (online) seed(config)
        if (legacyFile != null && legacyFile.exists()) migrate(config, type, legacyFile)
        config.apply(entries, identity.scopes)
        return config
    }

    /** [register] for a reified [T]. */
    suspend inline fun <reified T : Any> register(
        feature: String,
        section: String? = null,
        legacyFile: Path? = null,
    ): StoredConfig<T> = register(feature, T::class.java, section, legacyFile)

    /** What the store holds for this server, as JSON and as an instance of the config class. */
    internal class StoredValues<T : Any>(val json: JsonObject, val value: T)

    /**
     * The values of a config that is a file now ([FileConfig]): the defaults of [type] overlaid with
     * the entries that apply to this server. Nothing is registered or seeded. Entries that do not fit
     * [type] are logged and the defaults returned.
     */
    internal fun <T : Any> storedValues(feature: String, section: String?, type: Class<T>): StoredValues<T> {
        check(started) { "ConfigStore.start has not been called yet" }
        val codec = ConfigCodec(type, effectiveDirectory, if (section == null) feature else "$feature.$section")
        try {
            val defaults = if (section == null) codec.defaults else JsonObject(mapOf(section to codec.defaults))
            val tree = ConfigTree.resolve(feature, defaults, entries, identity.scopes)
            val stored = if (section == null) tree else tree[section] as? JsonObject ?: codec.defaults
            return try {
                val value = codec.decode(stored)
                // Encoded again: without the keys the class does not know.
                StoredValues(codec.encode(value), value)
            } catch (e: Exception) {
                log.atSevere().withCause(e).log("The stored config of %s%s does not fit its class, using its defaults", feature, section?.let { ".$it" }.orEmpty())
                StoredValues(codec.defaults, codec.decode(codec.defaults))
            }
        } finally {
            // Not an effective config of the store any more (the file may say something else).
            codec.deleteFile()
        }
    }

    /** Runs [action] once the store answers for the first time after a start without it. */
    internal fun whenOnline(action: suspend () -> Unit) {
        pendingMigrations += action
    }

    /** The registered configs of [feature] on this server. */
    fun configsOf(feature: String): List<StoredConfig<*>> = configs.filter { it.feature == feature }

    /** Every feature with a registered config on this server. */
    fun features(): Set<String> = configs.mapTo(sortedSetOf()) { it.feature }

    private suspend fun seed(config: StoredConfig<*>) {
        try {
            withTimeout(STARTUP_TIMEOUT) { service.seedDefaults(config.feature, ConfigTree.topLevel(config.treeDefaults)) }
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            log.atWarning().log("Could not seed the defaults of %s (%s)", config.feature, e.toString())
        }
    }

    private suspend fun <T : Any> migrate(config: StoredConfig<T>, type: Class<T>, legacyFile: Path) {
        val legacy = try {
            config.codec.encode(SpongeConfigManager.yaml(type, legacyFile.parent, legacyFile.name).config)
        } catch (e: Exception) {
            log.atSevere().withCause(e).log("Could not read the legacy config %s, not migrating it", legacyFile)
            return
        }
        val changed = config.codec.defaults.filter { (key, default) -> legacy[key] != null && legacy[key] != default }
            .mapValues { (key, _) -> legacy.getValue(key) }
        if (changed.isEmpty()) {
            if (online) markMigrated(legacyFile)
            return
        }
        if (!online) {
            config.localOverrides = JsonObject(if (config.section == null) changed else mapOf(config.section to JsonObject(changed)))
            pendingMigrations += {
                config.localOverrides = null
                migrate(config, type, legacyFile)
            }
            log.atWarning().log("Using %s locally until the config store is reachable", legacyFile)
            return
        }

        try {
            migrateValues(config, changed)
            markMigrated(legacyFile)
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            config.localOverrides = JsonObject(if (config.section == null) changed else mapOf(config.section to JsonObject(changed)))
            log.atSevere().withCause(e).log("Migrating %s into the config store failed; using it locally", legacyFile)
        }
    }

    /**
     * Writes legacy [values] (top-level keys of [config]) into the store: into the global scope
     * while nobody edited that key globally yet (the first server to migrate defines the network
     * value), otherwise into this server's scope if the value differs from the global one.
     */
    private suspend fun migrateValues(config: StoredConfig<*>, values: Map<String, JsonElement>) {
        val current = withTimeout(STARTUP_TIMEOUT) { service.entriesOf(config.feature) }
        val globalTree = ConfigTree.resolve(config.feature, config.treeDefaults, current, listOf(ConfigScope.Global))
        val toGlobal = mutableMapOf<String, String>()
        val toServer = mutableMapOf<String, String>()
        for ((path, value) in values) {
            val key = config.key(path)
            val editedGlobally = current.any {
                it.scope == ConfigScope.Global.key && it.updatedBy != ConfigEntry.DEFAULT_AUTHOR &&
                    (it.key == key || it.key.startsWith("$key.") || key.startsWith("${it.key}."))
            }
            when {
                !editedGlobally -> toGlobal[key] = value.toString()
                ConfigTree.get(globalTree, key) != value -> toServer[key] = value.toString()
            }
        }
        val author = "migration:${identity.server}"
        withTimeout(STARTUP_TIMEOUT) {
            if (toGlobal.isNotEmpty()) service.setAll(config.feature, ConfigScope.Global.key, toGlobal, author)
            if (toServer.isNotEmpty()) service.setAll(config.feature, ConfigScope.Server(identity.server).key, toServer, author)
        }
        log.atInfo().log("Migrated %s: global %s, server %s", config.feature, toGlobal.keys, toServer.keys)
        refreshEntries(config.feature, current = null)
    }

    private fun markMigrated(file: Path) {
        try {
            file.moveTo(file.resolveSibling("${file.name}.migrated"), overwrite = true)
        } catch (e: Exception) {
            log.atWarning().withCause(e).log("Could not rename the migrated %s", file)
        }
    }

    /**
     * Reloads the entries of [feature] from the microservice and applies them. Returns `false`
     * when the microservice could not be reached (the current values stay).
     */
    suspend fun reloadFeature(feature: String): Boolean = reloadLocks.computeIfAbsent(feature) { Mutex() }.withLock {
        try {
            refreshEntries(feature, current = null)
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            log.atWarning().log("Could not reload the config of %s (%s)", feature, e.toString())
            return@withLock false
        }
        for (config in configsOf(feature)) config.apply(entries, identity.scopes)
        FeatureMetrics.configReloaded(feature)
        true
    }

    private suspend fun refreshEntries(feature: String, current: List<ConfigEntry>?) {
        val loaded = current ?: withTimeout(STARTUP_TIMEOUT) { service.entriesOf(feature) }
        mutex.withLock {
            entries = entries.filter { it.feature != feature } + loaded.filter { identity.applies(it.scope) }
            // Only one feature is fresh: `online` (complete state) stays as it is, and a cache from
            // a start without the microservice is not overwritten with a mixed state.
            if (online) writeCache()
        }
    }

    /** The RPC service, for the admin commands. */
    internal val rpcService: ConfigRpcService get() = service

    @Serializable
    private data class CacheFile(
        val server: String,
        val category: String,
        val savedAt: Long,
        val entries: List<ConfigEntry>,
    )
}
