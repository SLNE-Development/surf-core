package dev.slne.surf.core.core.client.commandcontrol

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.monitoring.metrics.timed
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.common.change.ChangeSubscription
import dev.slne.surf.core.core.common.change.ChangeTypes
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.commandcontrol.CommandGroup
import dev.slne.surf.core.core.common.commandcontrol.CommandGroups
import dev.slne.surf.core.core.common.commandcontrol.rpc.CommandControlRpcService
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.util.rethrowIfCancelled
import dev.slne.surf.monitoring.error.SurfErrorReporter
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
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

/**
 * The commandcontrol groups of this server (docs/commandcontrol.md), loaded from the microservice
 * ([CommandControlRpcService]) and reloaded on every `commandcontrol` change that concerns this
 * server. A copy is kept in `cache/commandcontrol.json` for starts without the microservice.
 */
object CommandControlStore {
    private val log = logger()
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineName("surf-core-commandcontrol") +
            SurfErrorReporter.coroutineHandler("commandcontrol")
    )
    private val mutex = Mutex()

    /**
     * Held while a reload loads and applies, so of two changes in quick succession the one that
     * loads later (and so sees the newer groups) is also applied later.
     */
    private val reloadMutex = Mutex()
    private val timeout = 10.seconds

    private val rpc by lazy { SurfCoreClient.rabbitApi.createRpcService<CommandControlRpcService>().timed() }
    internal var rpcOverride: CommandControlRpcService? = null

    /** The RPC service, for the admin commands. */
    val service: CommandControlRpcService get() = rpcOverride ?: rpc

    private val listeners = CopyOnWriteArrayList<(List<CommandGroup>) -> Unit>()
    private var subscription: ChangeSubscription? = null
    private var retryJob: Job? = null

    private lateinit var identity: ConfigIdentity
    private var cacheFile: Path? = null

    /** Every stored group that applies to this server (all three scopes), as last loaded. */
    @Volatile
    var stored: List<CommandGroup> = emptyList()
        private set

    /** The effective groups of this server ([CommandGroups.resolve] of [stored]). */
    @Volatile
    var groups: List<CommandGroup> = emptyList()
        private set

    /** Whether [stored] came from the microservice (`false`: from the cache file or nothing). */
    @Volatile
    var online = false
        private set

    /**
     * Loads the groups of this server; never throws because the microservice is unreachable (then
     * the cache is used and the store retries every 30 seconds). Needs [ConfigStore.start] first.
     */
    suspend fun start(identity: ConfigIdentity = ConfigStore.identity, dataPath: Path = ConfigStore.dataDirectory) {
        this.identity = identity
        cacheFile = dataPath.resolve("cache").resolve("commandcontrol.json")
        subscription?.unsubscribe()
        subscription = Changes.subscribe(ChangeTypes.COMMANDCONTROL) { change ->
            val changeScope = change.string("scope")
            if (changeScope == null || identity.applies(changeScope)) reload()
        }

        if (!reload()) {
            loadCache()
            retryJob = scope.launch {
                while (isActive && !online) {
                    delay(30.seconds)
                    reload()
                }
            }
        }
    }

    fun stop() {
        subscription?.unsubscribe()
        subscription = null
        retryJob?.cancel()
    }

    /** Calls [listener] with the new effective groups whenever they change. */
    fun onChange(listener: (List<CommandGroup>) -> Unit) {
        listeners += listener
    }

    /** The labels a sender with [hasPermission] may use on this server. */
    fun allowedCommands(hasPermission: (String) -> Boolean): Set<String> =
        CommandGroups.allowedCommands(groups, hasPermission)

    /** Reloads the groups from the microservice; `false` when it could not be reached. */
    suspend fun reload(): Boolean = reloadMutex.withLock {
        val loaded = try {
            withTimeout(timeout) { service.groupsFor(identity.server, identity.category) }
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            log.atWarning().log("commandcontrol groups not reachable (%s)", e.toString())
            return@withLock false
        }
        mutex.withLock {
            online = true
            apply(loaded)
            writeCache()
        }
        true
    }

    /**
     * Uses [groups] (for example a legacy config file) while the microservice has not answered
     * yet; ignored once it has.
     */
    fun useLocally(groups: List<CommandGroup>) {
        if (!online) apply(stored + groups)
    }

    /** Uses [loaded] as the stored groups (for tests and the cache). */
    internal fun apply(loaded: List<CommandGroup>) {
        stored = loaded
        val resolved = CommandGroups.resolve(loaded, identity.scopes)
        if (resolved == groups) return
        groups = resolved
        for (listener in listeners) {
            try {
                listener(resolved)
            } catch (e: Exception) {
                log.atSevere().withCause(e).log("commandcontrol listener failed")
            }
        }
    }

    private fun loadCache() {
        val file = cacheFile ?: return
        if (!file.exists()) {
            log.atWarning().log("No commandcontrol cache at %s: only players with the bypass see commands until the microservice answers", file)
            return
        }
        try {
            val cache = json.decodeFromString(CacheFile.serializer(), file.readText())
            apply(cache.groups.filter { identity.applies(it.scope) })
            log.atWarning().log("Starting from the commandcontrol cache (%d groups)", cache.groups.size)
        } catch (e: Exception) {
            log.atSevere().withCause(e).log("commandcontrol cache %s is unreadable", file)
        }
    }

    private fun writeCache() {
        val file = cacheFile ?: return
        try {
            file.parent.createDirectories()
            file.writeText(json.encodeToString(CacheFile.serializer(), CacheFile(System.currentTimeMillis(), stored)))
        } catch (e: Exception) {
            log.atWarning().withCause(e).log("Could not write the commandcontrol cache %s", file)
        }
    }

    @Serializable
    private data class CacheFile(val savedAt: Long, val groups: List<CommandGroup>)
}
