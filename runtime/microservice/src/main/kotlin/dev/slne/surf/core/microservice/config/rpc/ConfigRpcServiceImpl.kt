package dev.slne.surf.core.microservice.config.rpc

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.common.change.ChangeTypes
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.config.ConfigScope
import dev.slne.surf.core.core.common.config.ConfigTree
import dev.slne.surf.core.core.common.config.FEATURE_SWITCHES
import dev.slne.surf.core.core.common.config.rpc.ConfigRpcService
import dev.slne.surf.core.core.common.util.rethrowIfCancelled
import dev.slne.surf.core.microservice.config.repository.ConfigEntryRepository

object ConfigRpcServiceImpl : ConfigRpcService {
    private val log = logger()

    override suspend fun entriesFor(server: String, category: String): List<ConfigEntry> =
        ConfigEntryRepository.entriesInScopes(ConfigIdentity(server, category).scopes.map { it.key })

    override suspend fun entriesOf(feature: String): List<ConfigEntry> = ConfigEntryRepository.entriesOf(feature)

    override suspend fun seedDefaults(feature: String, defaults: Map<String, String>): List<String> {
        requireFeature(feature)
        defaults.forEach { (key, value) -> validate(key, value) }
        val inserted = ConfigEntryRepository.seed(feature, ConfigScope.Global.key, defaults)
        if (inserted.isNotEmpty()) {
            log.atInfo().log("Seeded defaults of %s: %s", feature, inserted)
        }
        return inserted
    }

    override suspend fun set(feature: String, scope: String, key: String, value: String, author: String): ConfigEntry =
        writeAll(feature, scope, mapOf(key to value), author).single()

    override suspend fun setAll(feature: String, scope: String, values: Map<String, String>, author: String): Int =
        writeAll(feature, scope, values, author).size

    override suspend fun reset(feature: String, scope: String, key: String, default: String?, author: String): Int {
        requireFeature(feature)
        requireScope(scope)
        validate(key, default)
        val deleted = ConfigEntryRepository.reset(feature, scope, key, default)
        log.atInfo().log("%s reset %s %s in %s (%d entries removed)", author, feature, key, scope, deleted)
        announce(feature, scope, listOf(key))
        return deleted
    }

    private suspend fun writeAll(feature: String, scope: String, values: Map<String, String>, author: String): List<ConfigEntry> {
        requireFeature(feature)
        requireScope(scope)
        require(values.isNotEmpty()) { "Nothing to set" }
        values.forEach { (key, value) -> validate(key, value) }
        val entries = ConfigEntryRepository.setAll(feature, scope, values, author.take(64))
        log.atInfo().log("%s set %s %s in %s", author, feature, values.keys, scope)
        announce(feature, scope, values.keys)
        return entries
    }

    private suspend fun announce(feature: String, scope: String, keys: Collection<String>) {
        val change = if (feature == FEATURE_SWITCHES) {
            ChangeTypes.features(scope, keys)
        } else {
            ChangeTypes.config(feature, scope, keys)
        }
        // The value is committed: a failed publish must not fail the call. Servers that miss the
        // message pick the change up with their next resync (config-store.md, "Resync").
        try {
            Changes.publish(change)
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            log.atWarning().withCause(e).log("Could not publish %s; servers pick it up with their next resync", change)
        }
    }

    private fun requireFeature(feature: String) {
        require(feature.isNotBlank() && feature.length <= 64) { "Invalid feature '$feature'" }
    }

    private fun requireScope(scope: String) {
        requireNotNull(ConfigScope.parse(scope)) { "Invalid scope '$scope' (global, category:<c> or server:<s>)" }
    }

    private fun validate(key: String, value: String?) {
        ConfigTree.segments(key)
        require(key.length <= 255) { "Config key too long: $key" }
        if (value != null) ConfigTree.parse(value)
    }
}
