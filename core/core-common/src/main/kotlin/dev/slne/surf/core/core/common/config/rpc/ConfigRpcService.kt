package dev.slne.surf.core.core.common.config.rpc

import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.rabbitmq.api.rpc.RpcService

/**
 * The config store (`config_entries`), owned by the microservice. Values travel as JSON text.
 *
 * Every write announces itself on the change bus (`config` / `features` messages, see
 * `docs/change-events.md`), so all servers reload.
 */
@RpcService
interface ConfigRpcService {
    /** Every entry that applies to a server named [server] in [category], of all features. */
    suspend fun entriesFor(server: String, category: String): List<ConfigEntry>

    /** Every entry of [feature] in every scope. */
    suspend fun entriesOf(feature: String): List<ConfigEntry>

    /**
     * Seeds the defaults of [feature]: [defaults] maps a top-level key to its default value (JSON
     * text). Keys that have no global entry yet are inserted with author
     * [ConfigEntry.DEFAULT_AUTHOR]; global entries still authored [ConfigEntry.DEFAULT_AUTHOR]
     * follow a changed default; entries someone edited are never changed. No change message is
     * published (a default only matters where nothing overrides it). Returns the written keys.
     */
    suspend fun seedDefaults(feature: String, defaults: Map<String, String>): List<String>

    /**
     * Sets [key] of [feature] in [scope] to [value] (JSON text), by [author]. Returns the stored
     * entry.
     */
    suspend fun set(feature: String, scope: String, key: String, value: String, author: String): ConfigEntry

    /**
     * Sets several keys of [feature] in [scope] at once (one transaction, one change message).
     * Returns how many entries were written.
     */
    suspend fun setAll(feature: String, scope: String, values: Map<String, String>, author: String): Int

    /**
     * Removes [key] of [feature] in [scope] and every deeper key below it (`key.*`) in that scope.
     * When [default] is given (only meaningful for the global scope), [key] is written back with
     * that value as a seeded default. Returns how many entries were removed.
     */
    suspend fun reset(feature: String, scope: String, key: String, default: String?, author: String): Int
}
