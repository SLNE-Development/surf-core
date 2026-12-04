package dev.slne.surf.core.core.client.feature

import dev.slne.surf.core.core.common.monitoring.CoreMonitoring
import dev.slne.surf.core.core.common.monitoring.FeatureMetrics
import dev.slne.surf.api.core.config.createSpongeYmlConfigManager
import dev.slne.surf.api.core.config.surfConfigApi
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.feature.SurfFeatures
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.config.ConfigTree
import dev.slne.surf.core.core.common.config.FEATURE_SWITCHES
import dev.slne.surf.core.core.common.util.rethrowIfCancelled
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.moveTo
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import org.spongepowered.configurate.objectmapping.ConfigSerializable

/** One feature a platform hosts, as far as switching it on or off is concerned. */
data class FeatureDescriptor(
    val name: String,
    /** `false` for the core: it always runs. */
    val switchable: Boolean = true,
    /** Whether the feature runs when no switch says otherwise. */
    val enabledByDefault: Boolean = true,
    /** Features this one cannot run without (only those hosted on the same platform count). */
    val dependencies: Set<String> = FeatureDependencies.of(name),
)

/** What [FeatureSwitches.decide] decided. */
data class FeatureDecision(
    /** Features to load, in the platform's order. */
    val enabled: List<String>,
    /** Features switched off. */
    val switchedOff: List<String>,
    /** Features that are switched on but refuse to start, with the dependency that is off. */
    val refused: Map<String, String>,
) {
    val disabled: Set<String> get() = (switchedOff + refused.keys).toSet()
}

/**
 * The features that need another feature on the same server. Derived from what each feature
 * calls while loading and enabling; a dependency that the platform does not host is ignored.
 */
object FeatureDependencies {
    private val dependencies: Map<String, Set<String>> = mapOf(
        "chat" to setOf("settings"),
        "friends" to setOf("settings", "chat"),
        "clan" to setOf("settings", "chat"),
        "nametag" to setOf("settings", "clan", "contentcreator"),
        "tab" to setOf("clan", "contentcreator", "playtime"),
        "profile" to setOf("settings", "friends", "playtime"),
        "minimap" to setOf("clan", "friends"),
        // their gates are join requirements
        "maintenance" to setOf("join"),
        "discord-link" to setOf("join"),
    )

    fun of(feature: String): Set<String> = dependencies[feature].orEmpty()
}

/**
 * Feature switches (plan §6): entries of the pseudo-feature [FEATURE_SWITCHES] in the config
 * store, key = feature name, value = `true`/`false`, usually in scope `server:<s>` or
 * `category:<c>`. Decided once at start-up (from the cache file when the microservice is not
 * reachable); changing a switch takes effect on the next restart.
 *
 * A switched-off feature loads nothing on this server and its API throws
 * `FeatureDisabledException`. A feature whose dependency is off refuses to start.
 */
object FeatureSwitches {
    private val log = logger()

    /** What [load] decided from, for [recheck]. */
    private class Loaded(val features: List<FeatureDescriptor>, val legacy: Map<String, Boolean>, val decision: FeatureDecision)

    @Volatile
    private var loaded: Loaded? = null

    /** Pure decision, see [FeatureSwitches]. [switches] overrides [FeatureDescriptor.enabledByDefault]. */
    fun decide(features: List<FeatureDescriptor>, switches: Map<String, Boolean>): FeatureDecision {
        val hosted = features.map { it.name }.toSet()
        val switchedOff = features.filter { it.switchable && !(switches[it.name] ?: it.enabledByDefault) }
            .map { it.name }
        val off = switchedOff.toMutableSet()
        val refused = linkedMapOf<String, String>()
        // Features come in dependency order, so one pass resolves chains (a refused feature
        // makes its dependents refuse too).
        for (feature in features) {
            if (feature.name in off) continue
            val missing = feature.dependencies.firstOrNull { it in hosted && it in off } ?: continue
            refused[feature.name] = missing
            off += feature.name
        }
        return FeatureDecision(features.map { it.name }.filter { it !in off }, switchedOff, refused)
    }

    /**
     * Decides the features of this server from the store ([ConfigStore.start] must have run),
     * imports a legacy `features.yml` from [pluginDataPath] once, seeds the defaults, logs the
     * outcome and makes the APIs of disabled features throw.
     */
    suspend fun load(features: List<FeatureDescriptor>, pluginDataPath: Path): FeatureDecision {
        val identity = ConfigStore.identity
        val switchable = features.filter { it.switchable }
        val defaults = JsonObject(switchable.associate { it.name to JsonPrimitive(it.enabledByDefault) })

        val legacy = importLegacyFile(pluginDataPath, switchable.map { it.name }.toSet())
        if (ConfigStore.online) {
            try {
                withTimeout(ConfigStore.STARTUP_TIMEOUT) {
                    ConfigStore.rpcService.seedDefaults(FEATURE_SWITCHES, ConfigTree.topLevel(defaults))
                }
            } catch (e: Exception) {
                rethrowIfCancelled(e)
                log.atWarning().log("Could not seed the feature switch defaults (%s)", e.toString())
            }
        }

        val decision = decide(features, switches(switchable, legacy))
        loaded = Loaded(features, legacy, decision)
        if (!ConfigStore.online && ConfigStore.entries.none { it.feature == FEATURE_SWITCHES }) {
            log.atWarning().log(
                "Feature switches decided without the config store and without a cache: every feature runs with its default. They are checked again once the store is reachable."
            )
        }
        SurfFeatures.install(identity.server, decision.enabled.toSet(), decision.disabled)
        FeatureMetrics.featureStates(decision.enabled, decision.disabled)
        if (CoreMonitoring.FEATURE in decision.disabled) CoreMonitoring.switchOff()

        log.atInfo().log("Features on %s: %s", identity.server, decision.enabled.joinToString(", "))
        if (decision.switchedOff.isNotEmpty()) {
            log.atInfo().log("Switched off on %s: %s", identity.server, decision.switchedOff.joinToString(", "))
        }
        for ((feature, dependency) in decision.refused) {
            log.atSevere().log(
                "Feature '%s' does not start on %s: it needs '%s', which is switched off. Switch '%s' on or '%s' off (/surfcore config set features %s false --server %s).",
                feature, identity.server, dependency, dependency, feature, feature, identity.server
            )
        }
        return decision
    }

    /** The switches of [switchable] features from the store's current entries, plus [legacy]. */
    private fun switches(switchable: List<FeatureDescriptor>, legacy: Map<String, Boolean>): Map<String, Boolean> {
        val defaults = JsonObject(switchable.filter { it.switchable }.associate { it.name to JsonPrimitive(it.enabledByDefault) })
        val resolved = ConfigTree.resolve(FEATURE_SWITCHES, defaults, ConfigStore.entries, ConfigStore.identity.scopes)
        return resolved.mapNotNull { (name, value) ->
            (value as? JsonPrimitive)?.booleanOrNull?.let { name to it }
        }.toMap() + legacy
    }

    /**
     * Decides again from the store's current entries (called by the [ConfigStore] once it reaches
     * the microservice after a start without it, and when it heals missed switch changes). The
     * running features do not change: a different outcome is logged as SEVERE with the restart it
     * needs and counted in the `feature.switches.outdated` metric. Returns the new decision when
     * it differs, else `null`.
     */
    fun recheck(): FeatureDecision? {
        val loaded = loaded ?: return null
        val now = decide(loaded.features, switches(loaded.features, loaded.legacy))
        if (now.enabled == loaded.decision.enabled) return null
        FeatureMetrics.featureSwitchesOutdated()
        log.atSevere().log(
            "The feature switches of %s differ from the ones it started with (running: %s; store: %s). Restart the server to apply them.",
            ConfigStore.identity.server, loaded.decision.enabled.joinToString(", "), now.enabled.joinToString(", ")
        )
        return now
    }

    /** Forgets the last decision, for tests. */
    internal fun resetForTests() {
        loaded = null
    }

    /**
     * Phase A's `features.yml`: imported once into the store as `server:<this server>` entries
     * (renamed to `features.yml.imported` afterwards). While the store is unreachable its values
     * are returned and used for this start only.
     */
    private suspend fun importLegacyFile(pluginDataPath: Path, switchable: Set<String>): Map<String, Boolean> {
        val file = pluginDataPath.resolve("features.yml")
        if (!file.exists()) return emptyMap()

        val values = try {
            surfConfigApi.createSpongeYmlConfigManager<LegacyFeatureSwitchesConfig>(pluginDataPath, "features.yml")
                .config.features.filterKeys { it in switchable }
        } catch (e: Exception) {
            log.atSevere().withCause(e).log("Could not read %s, ignoring it", file)
            return emptyMap()
        }
        if (!ConfigStore.online) {
            log.atWarning().log("Using %s for this start; it is imported once the config store is reachable", file)
            return values
        }
        try {
            if (values.isNotEmpty()) {
                withTimeout(ConfigStore.STARTUP_TIMEOUT) {
                    ConfigStore.rpcService.setAll(
                        FEATURE_SWITCHES,
                        ConfigScope.Server(ConfigStore.identity.server).key,
                        values.mapValues { (_, on) -> on.toString() },
                        "migration:${ConfigStore.identity.server}"
                    )
                }
                ConfigStore.reloadFeature(FEATURE_SWITCHES)
            }
            file.moveTo(file.resolveSibling("features.yml.imported"), overwrite = true)
            log.atInfo().log("Imported %s into the config store: %s", file, values)
            return emptyMap()
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            log.atSevere().withCause(e).log("Importing %s failed; using it for this start", file)
            return values
        }
    }
}

/** Phase A's `features.yml` (`features: {name: bool}`), only read to import it. */
@ConfigSerializable
data class LegacyFeatureSwitchesConfig(
    val features: MutableMap<String, Boolean> = linkedMapOf(),
)
