package dev.slne.surf.core.core.client.i18n

import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import dev.slne.surf.monitoring.metrics.timed
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.client.settings.service.SettingsService
import dev.slne.surf.core.core.common.change.ChangeSubscription
import dev.slne.surf.core.core.common.change.ChangeTypes
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.i18n.rpc.TranslationsRpcService
import dev.slne.surf.core.api.i18n.TranslationRegistration
import dev.slne.surf.core.core.common.i18n.rpc.TranslationSeedResult
import dev.slne.surf.core.i18n.DefaultTranslations
import dev.slne.surf.core.i18n.TranslationFiles
import dev.slne.surf.core.i18n.TranslationNamespaces
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.i18n.TranslationBundle
import dev.slne.surf.core.i18n.Translator
import java.nio.file.Path
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import net.kyori.adventure.text.Component

/**
 * The texts of every feature on a client platform and the language of each player.
 *
 * Lifecycle, driven by the platform's `i18n` feature:
 * 1. [load] once RabbitMQ is connected: the defaults of the jar, then the cache file of the last
 *    start on top, then the texts of the microservice (which also rewrites the cache file). If the
 *    microservice is unreachable the server starts with the defaults and the cache.
 * 2. [connectChangeBus]: every server reloads the texts named by a `translation` change on
 *    [Changes] (`docs/change-events.md`).
 *
 * Plugins add their own namespaces with [register] (`SurfTranslationsApi.registerTranslations`),
 * before or after [load]: their defaults join the jar's at once and are seeded into the
 * microservice's table in the background once [load] ran.
 *
 * Every lookup falls back from the player's language to German, then to the key itself, see
 * [Translator]. See `docs/translations.md`.
 */
object SurfTranslations {
    private val log = logger()

    /** The texts in use, the defaults of the jar overlaid with the texts of the microservice. */
    val bundle = TranslationBundle()

    /** Renders keys with the texts of [bundle]. */
    val translator = Translator(bundle)

    /** How long the start waits for the microservice before using the cache file. */
    private val LOAD_TIMEOUT = 10.seconds

    private val cacheJson = Json { prettyPrint = true }
    private val cacheSerializer = MapSerializer(String.serializer(), MapSerializer(String.serializer(), String.serializer()))

    private val defaultRpc by lazy { SurfCoreClient.rabbitApi.createRpcService<TranslationsRpcService>().timed() }

    /** Replaces the microservice's translations service in tests. */
    @Volatile
    internal var rpcOverride: TranslationsRpcService? = null

    private val rpc: TranslationsRpcService get() = rpcOverride ?: defaultRpc

    /** The microservice's translations service, for the admin actions. */
    internal val rpcService: TranslationsRpcService get() = rpc

    /** Serialises reloads, so a change that arrives during a full reload is applied after it. */
    private val reloadLock = Mutex()

    /** The defaults of surf-core's jar, language to key to text. */
    private val coreDefaults: Map<String, Map<String, String>> by lazy { DefaultTranslations.load(javaClass.classLoader) }

    /** surf-core's own namespaces (`common`, `friends`, …), which no plugin may register. */
    private val coreNamespaces: Set<String> by lazy {
        coreDefaults.values.flatMap { it.keys }.mapTo(hashSetOf(), TranslationNamespaces::of)
    }

    /** The defaults plugins registered, namespace to language to key to text. */
    private val pluginDefaults = ConcurrentHashMap<String, Map<String, Map<String, String>>>()

    /** The defaults of surf-core and of every registered plugin namespace, language to key to text. */
    private val defaults: Map<String, Map<String, String>>
        get() {
            val result = HashMap<String, MutableMap<String, String>>()
            coreDefaults.forEach { (language, texts) -> result.getOrPut(language) { HashMap() }.putAll(texts) }
            pluginDefaults.values.forEach { namespace ->
                namespace.forEach { (language, texts) -> result.getOrPut(language) { HashMap() }.putAll(texts) }
            }
            return result
        }

    /** Whether [load] ran, so registered namespaces can be seeded right away. */
    @Volatile
    private var loaded = false

    /** Seeds plugin defaults without blocking the plugin that registers them. */
    private val seedScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineName("surf-core-i18n") + SurfErrorReporter.coroutineHandler("i18n")
    )

    /** Cancels seeds still running; called when the connections close (they would fail anyway). */
    fun stop() {
        seedScope.coroutineContext.cancelChildren()
    }

    /** The texts last received from the microservice, language to key to text (cached on disk). */
    private val remote = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()

    @Volatile
    private var cacheFile: Path? = null

    /**
     * Loads the texts, see the lifecycle above. [pluginDataPath] is the root of the plugin folder;
     * the cache file is `cache/translations.json` in it.
     */
    suspend fun load(pluginDataPath: Path) {
        cacheFile = pluginDataPath.resolve("cache").resolve("translations.json")

        readCache()?.let { cached -> cached.forEach { (language, texts) -> remote[language] = ConcurrentHashMap(texts) } }
        publishBundle()

        try {
            reloadAll()
        } catch (e: Exception) {
            log.atWarning().log(
                "Could not load the translations from the microservice, starting with %s: %s",
                if (remote.isEmpty()) "the defaults of the jar" else "the cache file",
                e.toString()
            )
        }

        loaded = true
        pluginDefaults.keys.forEach(::seedLater)
    }

    /**
     * Registers the texts of a plugin's [namespace], `i18n/<namespace>/<language>.yml` read from
     * [classLoader], see `SurfTranslationsApi.registerTranslations`. Registering a namespace again
     * replaces its texts.
     */
    fun register(namespace: String, classLoader: ClassLoader): TranslationRegistration {
        if (!TranslationNamespaces.isValid(namespace)) return TranslationRegistration.InvalidNamespace(namespace)
        if (namespace in coreNamespaces) return TranslationRegistration.ReservedNamespace(namespace)

        val files = try {
            DefaultTranslations.featureFiles(namespace, classLoader)
        } catch (e: IllegalArgumentException) {
            return TranslationRegistration.InvalidFiles(namespace, listOf(e.message ?: e.toString()))
        }
        if (files.none { it.texts.isNotEmpty() }) return TranslationRegistration.NoTexts(namespace)

        val outside = files.flatMap { file ->
            file.texts.keys.filterNot { TranslationNamespaces.contains(namespace, it) }
                .map { "${DefaultTranslations.ROOT}/$namespace/${file.language}.yml: $it does not start with '$namespace.'" }
        }
        if (outside.isNotEmpty()) return TranslationRegistration.InvalidFiles(namespace, outside)

        val replaced = pluginDefaults.put(namespace, files.associate { it.language to it.texts }) != null
        publishBundle()

        val keys = files.flatMapTo(hashSetOf()) { it.texts.keys }.size
        val warnings = TranslationFiles.problems(namespace, classLoader)
        log.atInfo().log(
            "Translations: %s namespace '%s' with %d keys%s",
            if (replaced) "re-registered" else "registered", namespace, keys,
            if (warnings.isEmpty()) "" else ", problems: ${warnings.joinToString("; ")}"
        )

        seedLater(namespace)
        return TranslationRegistration.Registered(namespace, keys, warnings)
    }

    /** The namespaces plugins registered. */
    fun registeredNamespaces(): Set<String> = pluginDefaults.keys.toSet()

    /** Forgets a registered namespace (tests). */
    internal fun unregister(namespace: String) {
        if (pluginDefaults.remove(namespace) != null) publishBundle()
    }

    private fun seedLater(namespace: String) {
        if (!loaded) return
        seedScope.launch { seed(namespace) }
    }

    /**
     * Seeds the defaults of [namespace] into the microservice's table, then reloads the
     * namespace's texts, so an edited or refreshed text applies here even before the change bus
     * is connected.
     */
    internal suspend fun seed(namespace: String) {
        val texts = pluginDefaults[namespace] ?: return
        try {
            val result = withTimeout(LOAD_TIMEOUT) { rpc.seedDefaults(namespace, texts) }
            if (result.status != TranslationSeedResult.Status.SEEDED) {
                log.atWarning().log("The microservice refused the texts of '%s': %s", namespace, result.problems)
                return
            }
            log.atInfo().log(
                "Translations of '%s' seeded: %d inserted, %d unedited texts refreshed",
                namespace, result.inserted, result.refreshed
            )
            for ((language, keys) in texts) reload(language, keys.keys.toList())
        } catch (e: Exception) {
            log.atWarning().log(
                "Could not seed the translations of '%s', using the defaults of its jar: %s", namespace, e.toString()
            )
        }
    }

    /** Reloads every text from the microservice and rewrites the cache file. Returns the number of texts. */
    suspend fun reloadAll(): Int = reloadLock.withLock {
        val texts = withTimeout(LOAD_TIMEOUT) { rpc.findAllTranslations() }
        remote.clear()
        texts.forEach { (language, keys) -> remote[language] = ConcurrentHashMap(keys) }
        publishBundle()
        writeCache()
        FeatureMetrics.translationsReloaded()
        texts.values.sumOf { it.size }
    }

    /** Reloads [keys] of [language] (every key if empty) from the microservice. */
    suspend fun reload(language: String, keys: List<String>) = reloadLock.withLock {
        val texts = rpc.findTranslations(language, keys)
        val defaults = defaults
        FeatureMetrics.translationsReloaded()
        val stored = remote.getOrPut(language) { ConcurrentHashMap() }

        if (keys.isEmpty()) {
            stored.clear()
            stored.putAll(texts)
            bundle.replaceLanguage(language, (defaults[language].orEmpty()) + texts)
        } else {
            for (key in keys) {
                val text = texts[key]
                if (text != null) stored[key] = text else stored.remove(key)

                val effective = text ?: defaults[language]?.get(key)
                if (effective != null) bundle.set(language, key, effective) else bundle.remove(language, key)
            }
        }
        writeCache()
    }

    /**
     * Starts reloading the texts named by every `translation` change on the change bus
     * ([ChangeTypes.TRANSLATION], `docs/change-events.md`). Called once per process.
     */
    fun connectChangeBus() {
        if (changeSubscription != null) return
        changeSubscription = Changes.subscribe(ChangeTypes.TRANSLATION) { change ->
            val language = change.string("language")?.let(Languages::supported) ?: run {
                log.atWarning().log("Ignoring a translation change without a known language: %s", change)
                return@subscribe
            }
            try {
                reload(language, change.strings("keys").orEmpty())
            } catch (e: Exception) {
                log.atWarning().withCause(e).log("Could not reload the translations of %s", change)
            }
        }
    }

    @Volatile
    private var changeSubscription: ChangeSubscription? = null

    /**
     * The language of the player identified by [uuid]: the setting `language:override` if they
     * chose a language, otherwise the language of their client (`de_*` → German, everything else
     * → English). Players not connected to this server get [Languages.FALLBACK].
     */
    fun language(uuid: UUID): String {
        val override = SettingsService.getSettingValueOrDefault(uuid, SettingKeys.LANGUAGE_OVERRIDE.name)
            ?.let(SettingKeys.LANGUAGE_OVERRIDE::deserialize)
        override?.language?.let { return it }

        return Languages.ofLocale(I18nPlatform.INSTANCE.clientLocale(uuid))
    }

    /** [key] rendered in [language] with [placeholders], see [Translator.translate]. */
    fun translate(language: String, key: String, vararg placeholders: Pair<String, Any?>): Component =
        translator.translate(key, language, placeholders.toMap())

    /** [key] rendered in the language of the player [uuid] with [placeholders]. */
    fun translate(uuid: UUID, key: String, vararg placeholders: Pair<String, Any?>): Component =
        translator.translate(key, language(uuid), placeholders.toMap())

    private fun publishBundle() = synchronized(this) {
        val defaults = defaults
        val languages = defaults.keys + remote.keys
        bundle.replaceAll(languages.associateWith { language -> defaults[language].orEmpty() + remote[language].orEmpty() })
    }

    private fun readCache(): Map<String, Map<String, String>>? {
        val file = cacheFile ?: return null
        if (!file.exists()) return null

        return try {
            cacheJson.decodeFromString(cacheSerializer, file.readText())
        } catch (e: Exception) {
            log.atWarning().log("Ignoring the unreadable translation cache %s: %s", file, e.toString())
            null
        }
    }

    private suspend fun writeCache() {
        val file = cacheFile ?: return
        val snapshot = remote.mapValues { (_, texts) -> texts.toSortedMap() as Map<String, String> }.toSortedMap()

        withContext(Dispatchers.IO) {
            try {
                file.parent.createDirectories()
                file.writeText(cacheJson.encodeToString(cacheSerializer, snapshot))
            } catch (e: Exception) {
                log.atWarning().log("Could not write the translation cache %s: %s", file, e.toString())
            }
        }
    }
}
