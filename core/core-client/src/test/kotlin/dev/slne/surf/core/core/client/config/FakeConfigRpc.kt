package dev.slne.surf.core.core.client.config

import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.config.rpc.ConfigRpcService

/** In-memory stand-in for the microservice's config store. */
internal class FakeConfigRpc : ConfigRpcService {
    val entries = mutableListOf<ConfigEntry>()

    /** `false`: every call fails, as with a microservice that does not answer. */
    var reachable = true

    private fun checkReachable() = check(reachable) { "microservice not reachable" }

    override suspend fun entriesFor(server: String, category: String): List<ConfigEntry> {
        checkReachable()
        return entries.filter { ConfigIdentity(server, category).applies(it.scope) }
    }

    override suspend fun entriesOf(feature: String): List<ConfigEntry> {
        checkReachable()
        return entries.filter { it.feature == feature }
    }

    override suspend fun seedDefaults(feature: String, defaults: Map<String, String>): List<String> {
        checkReachable()
        val missing = defaults.filterKeys { key -> entries.none { it.feature == feature && it.scope == "global" && it.key == key } }
        missing.forEach { (key, value) -> entries += ConfigEntry(feature, "global", key, value) }
        return missing.keys.toList()
    }

    override suspend fun set(feature: String, scope: String, key: String, value: String, author: String): ConfigEntry {
        checkReachable()
        entries.removeIf { it.feature == feature && it.scope == scope && it.key == key }
        return ConfigEntry(feature, scope, key, value, 1, author).also { entries += it }
    }

    override suspend fun setAll(feature: String, scope: String, values: Map<String, String>, author: String): Int {
        values.forEach { (key, value) -> set(feature, scope, key, value, author) }
        return values.size
    }

    override suspend fun reset(feature: String, scope: String, key: String, default: String?, author: String): Int {
        val removed = entries.count { it.feature == feature && it.scope == scope && it.key == key }
        entries.removeIf { it.feature == feature && it.scope == scope && it.key == key }
        if (default != null) entries += ConfigEntry(feature, scope, key, default)
        return removed
    }
}
