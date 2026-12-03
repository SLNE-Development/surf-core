package dev.slne.surf.core.core.client.config

import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import dev.slne.surf.monitoring.metrics.timed
import dev.slne.surf.api.core.config.manager.SpongeConfigManager
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.change.ChangeTypes
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.config.ConfigTree
import dev.slne.surf.core.core.common.config.FEATURE_SWITCHES
import dev.slne.surf.core.core.common.config.rpc.ConfigRpcService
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

    private val rpc by lazy { SurfCoreClient.rabbitApi.createRpcService<ConfigRpcService>().timed() }
    internal var rpcOverride: ConfigRpcService? = null
    private val service get() = rpcOverride ?: rpc

    private val configs = CopyOnWriteArrayList<StoredConfig<*>>()
    private var retryJob: Job? = null

    lateinit var identity: ConfigIdentity
        private set
    private lateinit var dataPath: Path

    /** Every entry that applies to this server, as last loaded. */
    @Volatile
    var entries: List<ConfigEntry> = emptyList()
        private set

    /** Whether the entries came from the microservice (`false`: from the cache file or nothing). */
    @Volatile
    var online: Boolean = false
        private set

    val started get() = ::identity.isInitialized

    /** The plugin folder the store keeps its cache in. */
    val dataDirectory: Path get() = dataPath

    private val cacheFile get() = dataPath.resolve("cache").resolve("config.json")
    internal val effectiveDirectory get() = dataPath.resolve("cache").resolve("effective")

    /**
     * Loads the entries of this server. Must be called once by the platform plugin before any
     * feature registers its config. Never throws because the microservice is unreachable.
     */
    suspend fun start(identity: ConfigIdentity, pluginDataPath: Path, timeout: Duration = STARTUP_TIMEOUT) {
        this.identity = identity
        this.dataPath = pluginDataPath
        Changes.subscribe(ChangeTypes.CONFIG) { change ->
            val scope = change.string("scope") ?: return@subscribe
            val feature = change.string("feature") ?: return@subscribe
            if (identity.applies(scope)) reloadFeature(feature)
        }
        Changes.subscribe(ChangeTypes.FEATURES) { change ->
            val scope = change.string("scope") ?: return@subscribe
            if (identity.applies(scope)) {
                reloadFeature(FEATURE_SWITCHES)
                log.atInfo().log("Feature switches changed (%s); they take effect on the next restart", change)
            }
        }

        if (!loadFromMicroservice(timeout)) {
            loadFromCache()
            retryJob = scope.launch { retryUntilOnline() }
        }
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

    private suspend fun retryUntilOnline() {
        while (scope.isActive && !online) {
            delay(30.seconds)
            if (loadFromMicroservice(STARTUP_TIMEOUT)) {
                for (config in configs) {
                    seed(config)
                    config.apply(entries, identity.scopes)
                }
            }
        }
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

    /** The registered configs of [feature] on this server. */
    fun configsOf(feature: String): List<StoredConfig<*>> = configs.filter { it.feature == feature }

    /** Every feature with a registered config on this server. */
    fun features(): Set<String> = configs.mapTo(sortedSetOf()) { it.feature }

    private suspend fun seed(config: StoredConfig<*>) {
        try {
            withTimeout(STARTUP_TIMEOUT) { service.seedDefaults(config.feature, ConfigTree.topLevel(config.treeDefaults)) }
        } catch (e: Exception) {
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
            log.atWarning().log("Using %s locally until the config store is reachable", legacyFile)
            return
        }

        try {
            migrateValues(config, changed)
            markMigrated(legacyFile)
        } catch (e: Exception) {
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
            online = true
            writeCache()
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
