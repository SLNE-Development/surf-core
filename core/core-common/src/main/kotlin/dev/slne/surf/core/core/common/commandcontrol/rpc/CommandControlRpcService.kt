package dev.slne.surf.core.core.common.commandcontrol.rpc

import dev.slne.surf.core.core.common.commandcontrol.CommandGroup
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import kotlinx.serialization.Serializable

/**
 * The commandcontrol groups (`"surf-core".command_control_groups`), owned by the microservice.
 * Every write announces itself as a `commandcontrol` change on `surf-core:changes`
 * (`docs/change-events.md`), so every server reloads its groups.
 */
@RpcService
interface CommandControlRpcService {
    /** Every group that applies to a server named [server] in [category] (all three scopes). */
    suspend fun groupsFor(server: String, category: String): List<CommandGroup>

    /** Every group of every scope. */
    suspend fun allGroups(): List<CommandGroup>

    /**
     * Creates or replaces the group [name] in [scope] with [permission] (empty: everybody) and
     * [commands]. Returns the stored group.
     */
    suspend fun setGroup(scope: String, name: String, permission: String, commands: List<String>, author: String): CommandGroup

    /**
     * Removes the group [name] from [scope]. A group of the defaults in the global scope is kept
     * without commands instead (otherwise the next start would seed it again). Returns `false`
     * when there was no such group.
     */
    suspend fun deleteGroup(scope: String, name: String, author: String): Boolean

    /**
     * Takes over the groups of a server's former `commandcontrol/config.yml` once: a group nobody
     * defined globally yet (or still a seeded default) is written globally, a group that differs
     * from the global one goes into `server:<server>`.
     */
    suspend fun migrateLegacy(server: String, groups: List<LegacyCommandGroup>): LegacyMigrationResult

    /** Announces a `commandcontrol` change for every server, after the table was edited directly. */
    suspend fun announceReload(author: String)
}

/** One `allowed-commands` entry of the former `commandcontrol/config.yml`. */
@Serializable
data class LegacyCommandGroup(val name: String, val permission: String, val commands: List<String>)

/** What [CommandControlRpcService.migrateLegacy] wrote: group names per target. */
@Serializable
data class LegacyMigrationResult(val global: List<String>, val server: List<String>, val unchanged: List<String>)
