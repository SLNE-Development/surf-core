package dev.slne.surf.core.api.command

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import java.util.*
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import dev.slne.surf.core.api.InternalSurfCoreApi

/**
 * The platform-neutral part of the command arguments of `surf-core-api-paper`, `-velocity` and
 * `-minestom` (`PlayerArgument`, `OfflinePlayerArgument`, `Surf*ServerArgument`,
 * `PermissionSurfServerArgument`): which names are suggested and which values are accepted. The
 * platform modules only bind it to their CommandAPI flavour, so the arguments behave the same on
 * every platform.
 *
 * Not meant for plugins; use the argument classes of your platform.
 */
@InternalSurfCoreApi
public object CommandArgumentLookups {
    /** The most names an argument suggests at once. */
    public const val SUGGESTION_LIMIT: Int = 500

    /** Lets a sender pick every server in a `PermissionSurfServerArgument`. */
    public const val ALL_SERVERS_PERMISSION: String = "surf.core.server.*"

    /** The online players [viewer] may see whose name starts with [input] (case-insensitive). */
    public fun onlinePlayerSuggestions(viewer: PlayerViewer, input: String): List<String> =
        SurfCoreApi.onlinePlayers(viewer).mapNotNull { player ->
            player.name?.takeIf { it.startsWith(input, ignoreCase = true) }
        }

    /**
     * The names suggested for an offline player: the online players [viewer] may see first, then
     * the known player names, at most [limit] in total and each name once. A vanished player the
     * viewer may not see only appears among the known names, exactly like an offline player.
     */
    public fun offlinePlayerSuggestions(viewer: PlayerViewer, input: String, limit: Int = SUGGESTION_LIMIT): List<String> =
        mergePlayerSuggestions(
            onlineNames = SurfCoreApi.onlinePlayers(viewer).mapNotNull { it.name },
            knownNames = { count -> SurfCoreApi.knownPlayerNames(input, count) },
            input = input,
            limit = limit,
        )

    /**
     * The merge behind [offlinePlayerSuggestions]: the [onlineNames] starting with [input] first,
     * then [knownNames] (asked for enough names to fill up after duplicates), without names that
     * are already listed (case-insensitive), at most [limit] in total.
     */
    internal fun mergePlayerSuggestions(
        onlineNames: List<String>,
        knownNames: (count: Int) -> List<String>,
        input: String,
        limit: Int,
    ): List<String> {
        val suggestions = ArrayList<String>()
        val listed = TreeSet(String.CASE_INSENSITIVE_ORDER)

        for (name in onlineNames) {
            if (suggestions.size >= limit) break
            if (!name.startsWith(input, ignoreCase = true)) continue
            suggestions += name
            listed += name
        }

        val remaining = limit - suggestions.size
        if (remaining > 0) {
            for (name in knownNames(remaining + listed.size)) {
                if (suggestions.size >= limit) break
                if (name in listed) continue
                suggestions += name
            }
        }
        return suggestions
    }

    private val lookupScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("OfflinePlayerArgument"))

    /**
     * The lookup an `OfflinePlayerArgument` hands to the command: [SurfCoreApi.player] for [name],
     * started right away on [Dispatchers.IO] (as before on Paper and Velocity; Minestom used
     * `Dispatchers.Default`). A failure of the lookup is thrown by `await()`; nothing is logged
     * elsewhere, so a command that does not await never learns about it.
     */
    public fun lookupOfflinePlayer(name: String): Deferred<SurfPlayer?> =
        lookupScope.async { SurfCoreApi.player(name) }

    /** The names of all backend servers. */
    public fun backendServerNames(): List<String> = SurfCoreApi.servers().filter { it.isBackend() }.map { it.name }

    /** The names of all proxies. */
    public fun proxyServerNames(): List<String> = SurfCoreApi.proxies().map { it.name }

    /** The names of all servers, backends and proxies. */
    public fun serverNames(): List<String> = SurfCoreApi.commonServers().map { it.name }

    /** The permission that lets a sender pick [server]: `surf.core.server.<name>`. */
    public fun serverPermission(server: CommonSurfServer): String = "surf.core.server.${server.name}"

    /**
     * Whether a sender with [hasPermission] may pick [server]: its [permissionOf] (on Paper the
     * registered Bukkit permission of the same name) or [ALL_SERVERS_PERMISSION].
     */
    public fun mayPick(
        server: CommonSurfServer,
        hasPermission: (String) -> Boolean,
        permissionOf: (CommonSurfServer) -> String = ::serverPermission,
    ): Boolean = hasPermission(permissionOf(server)) || hasPermission(ALL_SERVERS_PERMISSION)

    /** The names of the servers a sender with [hasPermission] may pick, see [mayPick]. */
    public fun permittedServerNames(
        hasPermission: (String) -> Boolean,
        permissionOf: (CommonSurfServer) -> String = ::serverPermission,
    ): List<String> = SurfCoreApi.commonServers().filter { mayPick(it, hasPermission, permissionOf) }.map { it.name }

    /** The server named [name] if a sender with [hasPermission] may pick it, see [mayPick]. */
    public fun permittedServer(
        name: String,
        hasPermission: (String) -> Boolean,
        permissionOf: (CommonSurfServer) -> String = ::serverPermission,
    ): CommonSurfServer? = SurfCoreApi.commonServer(name)?.takeIf { mayPick(it, hasPermission, permissionOf) }
}
