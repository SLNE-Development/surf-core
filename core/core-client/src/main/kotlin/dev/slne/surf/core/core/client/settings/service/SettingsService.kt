package dev.slne.surf.core.core.client.settings.service

import dev.slne.surf.api.core.util.freeze
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.core.util.mutableObject2ObjectMapOf
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.core.api.settings.setting.PlayerSetting
import dev.slne.surf.core.api.settings.setting.Setting
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.settings.command.SettingNames
import dev.slne.surf.core.core.client.settings.redis.PlayerSettingChangedRedisEvent
import dev.slne.surf.core.core.client.settings.redis.SettingsRegisteredRedisEvent
import dev.slne.surf.core.core.client.settings.rpc.settingsRpcService
import dev.slne.surf.core.core.client.util.retryWithBackoff
import dev.slne.surf.core.core.client.util.shouldLogRetryFailure
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val log = logger()

/**
 * Where [SettingsService] loads and stores player values and announces changes; replaced in tests.
 */
internal interface SettingsBackend {
    suspend fun findAllSettings(): List<Setting>
    suspend fun findPlayerSettings(playerUuid: UUID): Map<String, String>
    suspend fun savePlayerSettings(playerUuid: UUID, values: Map<String, String>)
    suspend fun createSettings(defaultValues: Map<String, String>): List<Setting>
    suspend fun publishSaved(playerUuid: UUID, values: Map<String, String>)
    suspend fun publishRegistered(names: Set<String>)

    /** The microservice and Redis. */
    object Remote : SettingsBackend {
        override suspend fun findAllSettings() = settingsRpcService.findAllSettings()

        override suspend fun findPlayerSettings(playerUuid: UUID) = settingsRpcService.findPlayerSettings(playerUuid)

        override suspend fun savePlayerSettings(playerUuid: UUID, values: Map<String, String>) {
            if (values.size == 1) {
                val (name, value) = values.entries.single()
                settingsRpcService.savePlayerSetting(playerUuid, name, value)
            } else {
                settingsRpcService.savePlayerSettings(playerUuid, values)
            }
        }

        override suspend fun createSettings(defaultValues: Map<String, String>) =
            settingsRpcService.createSettings(defaultValues)

        override suspend fun publishSaved(playerUuid: UUID, values: Map<String, String>) {
            for ((name, value) in values) {
                SurfCoreClient.redisApi.publishEvent(PlayerSettingChangedRedisEvent(playerUuid, name, value)).await()
            }
        }

        override suspend fun publishRegistered(names: Set<String>) {
            SurfCoreClient.redisApi.publishEvent(SettingsRegisteredRedisEvent(names)).await()
        }
    }
}

/**
 * The registered settings and the values of the players online on this server.
 *
 * Both are immutable snapshots that are replaced as a whole, so readers never see a half-updated
 * state.
 */
object SettingsService {
    private val registry = AtomicReference(SettingRegistry.EMPTY)

    /**
     * Serializes changes of [registry] that read from the microservice: a refresh reads every
     * setting and replaces the registry, a registration stores settings and adds them. Without it
     * a refresh that read before a registration was stored could replace the registry after the
     * registration added its settings, dropping them again.
     */
    private val registryWriteLock = Mutex()
    private val playerCache = ConcurrentHashMap<UUID, PlayerSettings>()
    private val changeListeners = CopyOnWriteArrayList<(playerUuid: UUID, settingNames: Set<String>) -> Unit>()
    private val loadListeners = CopyOnWriteArrayList<(playerUuid: UUID) -> Unit>()
    private val invalidateListeners = CopyOnWriteArrayList<(playerUuid: UUID) -> Unit>()

    @Volatile
    internal var backend: SettingsBackend = SettingsBackend.Remote

    /**
     * Calls [listener] whenever cached values of a player on this server change: with the changed
     * setting's name when one is changed, and with every non-default setting once their values are
     * loaded on join (their values were the defaults until then).
     */
    fun onPlayerSettingsChanged(listener: (playerUuid: UUID, settingNames: Set<String>) -> Unit) {
        changeListeners.add(listener)
    }

    /**
     * Calls [listener] whenever the values of a player are loaded into this server's cache: after
     * they are cached and before the [onPlayerSettingsChanged] listeners hear of them.
     */
    fun onPlayerSettingsLoaded(listener: (playerUuid: UUID) -> Unit) {
        loadListeners.add(listener)
    }

    /** Calls [listener] whenever the cached values of a player are dropped from this server. */
    fun onPlayerSettingsInvalidated(listener: (playerUuid: UUID) -> Unit) {
        invalidateListeners.add(listener)
    }

    private fun notifyChanged(playerUuid: UUID, settingNames: Set<String>) {
        if (settingNames.isEmpty()) return
        for (listener in changeListeners) {
            listener(playerUuid, settingNames)
        }
    }

    val settings: ObjectSet<Setting> get() = registry.get().all

    fun getSettingByName(name: String): Setting? = registry.get().byName[name]

    /**
     * The setting a player means with [input] (a setting name such as `chat:pings`, case-insensitive,
     * see [SettingNames.resolve]).
     */
    fun findSettingByInput(input: String): Setting? {
        val byName = registry.get().byName
        return SettingNames.resolve(input, byName.keys)?.let(byName::get)
    }

    /** The setting names to suggest for [input], see [SettingNames.suggestions]. */
    fun suggestSettingNames(input: String): List<String> =
        SettingNames.suggestions(input, registry.get().byName.keys)

    fun getSettingForPlayer(playerUuid: UUID, settingName: String): PlayerSetting? =
        playerCache[playerUuid]?.byName?.get(settingName)

    fun getSettingForPlayerOrDefault(playerUuid: UUID, settingName: String): PlayerSetting? {
        getSettingForPlayer(playerUuid, settingName)?.let { return it }

        val setting = getSettingByName(settingName) ?: return null
        return PlayerSetting(setting = setting, settingValue = setting.defaultValue)
    }

    fun getSettingValueOrDefault(playerUuid: UUID, settingName: String): String? =
        getSettingForPlayer(playerUuid, settingName)?.settingValue
            ?: getSettingByName(settingName)?.defaultValue

    /**
     * Every registered setting with the value of [playerUuid], or its default value where they
     * chose none.
     */
    fun getLoadedSettingsWithDefaults(playerUuid: UUID): ObjectSet<PlayerSetting> {
        val cached = playerCache[playerUuid]?.byName
        val known = registry.get().byName
        val result = mutableObjectSetOf<PlayerSetting>(known.size)

        for (setting in known.values) {
            result.add(
                cached?.get(setting.name)
                    ?: PlayerSetting(setting = setting, settingValue = setting.defaultValue)
            )
        }

        return result.freeze()
    }

    /**
     * Updates the cached value of [playerUuid], if their settings are cached and the value differs,
     * and notifies the [onPlayerSettingsChanged] listeners.
     */
    fun cachePlayerSetting(playerUuid: UUID, playerSetting: PlayerSetting) {
        val name = playerSetting.setting.name
        var changed = false

        playerCache.computeIfPresent(playerUuid) { _, existing ->
            if (existing.byName[name]?.settingValue == playerSetting.settingValue) {
                existing
            } else {
                changed = true
                existing.with(playerSetting)
            }
        }

        if (changed) notifyChanged(playerUuid, setOf(name))
    }

    /**
     * Applies a value of [playerUuid] that was saved on any server (see
     * [PlayerSettingChangedRedisEvent]) to this server's cache, if their settings are cached here.
     */
    fun applySavedSetting(playerUuid: UUID, settingName: String, value: String) {
        val setting = getSettingByName(settingName) ?: return
        cachePlayerSetting(playerUuid, PlayerSetting(setting = setting, settingValue = value))
    }

    /**
     * Stores the value and then updates this server's cache and tells every server, so the caches
     * of the servers (and the proxy) that have the settings of [playerUuid] cached are updated
     * too. If the microservice cannot store it, this throws and no cache changes.
     */
    suspend fun savePlayerSetting(playerUuid: UUID, playerSetting: PlayerSetting) {
        savePlayerSettings(playerUuid, listOf(playerSetting))
    }

    /**
     * [savePlayerSetting] for several values of [playerUuid]: stored in one call and one
     * transaction, so either all of them are stored (and cached) or none. Settings that are kept
     * in step with another one ([FriendHighlightSettings]) bring that one's value along.
     */
    suspend fun savePlayerSettings(playerUuid: UUID, requested: Collection<PlayerSetting>) {
        if (requested.isEmpty()) return

        val playerSettings = FriendHighlightSettings.withLinkedValues(playerUuid, requested) { uuid, name ->
            if (isCached(uuid)) getSettingValueOrDefault(uuid, name) else null
        }

        val values = LinkedHashMap<String, String>(playerSettings.size)
        for (playerSetting in playerSettings) {
            values[playerSetting.setting.name] = playerSetting.settingValue
        }

        backend.savePlayerSettings(playerUuid, values)

        for (playerSetting in playerSettings) {
            cachePlayerSetting(playerUuid, playerSetting)
        }

        try {
            backend.publishSaved(playerUuid, values)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Stored and cached here; other servers see it on the player's next join there.
            log.atWarning().log(
                "Saved the settings %s of %s, but could not tell the other servers: %s",
                values.keys, playerUuid, e.toString()
            )
        }
    }

    /** Whether the values of [playerUuid] are cached on this server. */
    fun isCached(playerUuid: UUID): Boolean = playerCache.containsKey(playerUuid)

    /**
     * The value [playerUuid] saved for [settingName], loaded from the microservice without caching
     * it; `null` if they saved none.
     */
    suspend fun loadSettingValue(playerUuid: UUID, settingName: String): String? =
        loadSettingValues(playerUuid)[settingName]

    /**
     * Every value [playerUuid] saved (setting name to value), loaded from the microservice with one
     * call and without caching them; settings they saved no value for are missing.
     */
    suspend fun loadSettingValues(playerUuid: UUID): Map<String, String> =
        backend.findPlayerSettings(playerUuid)

    /** Loads the values of [playerUuid] from the microservice into the cache. */
    suspend fun cachePlayerSettings(playerUuid: UUID) {
        val loaded = backend.findPlayerSettings(playerUuid)

        val byName = mutableObject2ObjectMapOf<String, PlayerSetting>(loaded.size)
        val currentSettings = registry.get().byName
        for ((settingName, value) in loaded) {
            val setting = currentSettings[settingName] ?: continue
            byName[settingName] = PlayerSetting(setting = setting, settingValue = value)
        }

        playerCache[playerUuid] = PlayerSettings(byName)
        for (listener in loadListeners) {
            listener(playerUuid)
        }
        notifyChanged(playerUuid, byName.keys.toSet())
    }

    /** The current join load of each player, see [cacheJoinedPlayerSettings]. */
    private val joinLoads = ConcurrentHashMap<UUID, Long>()
    private val joinLoadSequence = AtomicLong()

    /**
     * [cachePlayerSettings] for a player who just joined, tried again with a growing delay (at most
     * 30 s) for as long as they are online, so a microservice outage during the join does not leave
     * them without their settings for the whole session. Until the values are loaded, reads answer
     * with the defaults and changes are refused (see [isCached]).
     *
     * Each call is one load; a newer call for the same player (they rejoined) ends the older one,
     * which then neither writes nor drops the cache. Drops the cache again if the player already
     * left while it was loading, as their quit no longer clears it. Returns whether the values are
     * cached now; never throws (except on cancellation).
     */
    suspend fun cacheJoinedPlayerSettings(playerUuid: UUID, isOnline: () -> Boolean): Boolean {
        val load = joinLoadSequence.incrementAndGet()
        joinLoads[playerUuid] = load
        val isCurrent = { joinLoads[playerUuid] == load }

        try {
            retryWithBackoff(
                attempts = Int.MAX_VALUE,
                keepTrying = { isCurrent() && isOnline() },
                onFailure = { attempt, e ->
                    if (shouldLogRetryFailure(attempt)) {
                        log.atWarning().log(
                            "Could not load the settings of %s (attempt %d), retrying: %s",
                            playerUuid, attempt, e.toString()
                        )
                    }
                }
            ) {
                if (isCurrent()) cachePlayerSettings(playerUuid)
            }
        } finally {
            if (joinLoads.remove(playerUuid, load) && !isOnline()) {
                invalidatePlayerSettingsCache(playerUuid)
            }
        }

        return isCached(playerUuid)
    }

    fun invalidatePlayerSettingsCache(playerUuid: UUID) {
        playerCache.remove(playerUuid)
        for (listener in invalidateListeners) {
            listener(playerUuid)
        }
    }

    /**
     * The names of the settings this server declares (the built-in ones and those created through
     * the API on this server since startup). Only used to tell them apart in
     * `/surfcore settings list`: every setting stored in the database is known on every server,
     * because plugins may create settings on other servers (loaded on start, and again whenever a
     * server announces new settings with [SettingsRegisteredRedisEvent]).
     */
    private val declaredNames: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** Marks [names] as settings this server declares, see [declaredNames]. */
    fun declareSettings(names: Collection<String>) {
        declaredNames.addAll(names)
    }

    /** The known settings split into those this server declares and the others, see [declaredNames]. */
    fun settingsByDeclaration(): DeclaredSettings = partitionByDeclaration(settings, declaredNames)

    /** Reloads every setting stored in the database from the microservice. */
    suspend fun refreshSettings() = registryWriteLock.withLock {
        val loaded = backend.findAllSettings()

        val byName = mutableObject2ObjectMapOf<String, Setting>(loaded.size)
        for (setting in loaded) {
            byName[setting.name] = setting
        }

        registry.set(SettingRegistry(byName))
    }

    suspend fun createSetting(name: String, defaultValue: String): Setting =
        createSettings(mapOf(name to defaultValue)).getValue(name)

    /**
     * Registers the settings of [defaultValues] (setting name to default value) with one call to
     * the microservice, which stores new ones and updates the default of existing ones (the code
     * declaring a setting owns its default); returns every requested setting by name. Other
     * servers are told to reload the registry when a setting is new or its default changed, so
     * they accept its values (see [SettingsRegisteredRedisEvent]).
     */
    suspend fun createSettings(defaultValues: Map<String, String>): Map<String, Setting> {
        declareSettings(defaultValues.keys)
        if (defaultValues.isEmpty()) return emptyMap()

        val before = registry.get().byName
        val changed = defaultValues.filter { (name, default) -> before[name]?.defaultValue != default }.keys

        val result = LinkedHashMap<String, Setting>(defaultValues.size)
        for (name in defaultValues.keys) {
            if (name !in changed) result[name] = before.getValue(name)
        }

        if (changed.isNotEmpty()) {
            // stored and added under the lock, so no refresh that read before the store can drop them
            val created = registryWriteLock.withLock {
                backend.createSettings(defaultValues.filterKeys { it in changed }).also { created ->
                    registry.updateAndGet { current ->
                        val copy = mutableObject2ObjectMapOf<String, Setting>(current.byName.size + created.size)
                        copy.putAll(current.byName)
                        for (setting in created) {
                            copy[setting.name] = setting
                        }
                        SettingRegistry(copy)
                    }
                }
            }
            for (setting in created) {
                result[setting.name] = setting
            }

            try {
                backend.publishRegistered(changed)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.atWarning().log(
                    "Registered the settings %s, but could not tell the other servers: %s", changed, e.toString()
                )
            }
        }

        // built from what was stored, not read back from the registry, which a refresh may have
        // replaced meanwhile
        return defaultValues.keys.associateWith { name ->
            result[name] ?: error("The microservice did not return the setting $name")
        }
    }
}

/**
 * Known settings, split by whether this server declares them.
 *
 * @property declared settings this server declares, sorted by name
 * @property others settings stored in the database by other servers (or removed from the code),
 * sorted by name
 */
data class DeclaredSettings(val declared: List<Setting>, val others: List<Setting>)

/** Splits [settings] by whether their name is in [declaredNames]. */
internal fun partitionByDeclaration(settings: Collection<Setting>, declaredNames: Set<String>): DeclaredSettings {
    val (declared, others) = settings.sortedBy { it.name }.partition { it.name in declaredNames }
    return DeclaredSettings(declared, others)
}

/** An immutable snapshot of the registered settings. */
private class SettingRegistry(val byName: Object2ObjectOpenHashMap<String, Setting>) {
    val all: ObjectSet<Setting> = mutableObjectSetOf<Setting>(byName.size)
        .apply { addAll(byName.values) }
        .freeze()

    companion object {
        val EMPTY = SettingRegistry(mutableObject2ObjectMapOf())
    }
}

/** An immutable snapshot of the values one player chose. */
private class PlayerSettings(val byName: Object2ObjectOpenHashMap<String, PlayerSetting>) {
    val all: ObjectSet<PlayerSetting> = mutableObjectSetOf<PlayerSetting>(byName.size)
        .apply { addAll(byName.values) }
        .freeze()

    fun with(playerSetting: PlayerSetting): PlayerSettings {
        val copy = mutableObject2ObjectMapOf<String, PlayerSetting>(byName.size + 1)
        copy.putAll(byName)
        copy[playerSetting.setting.name] = playerSetting
        return PlayerSettings(copy)
    }
}
