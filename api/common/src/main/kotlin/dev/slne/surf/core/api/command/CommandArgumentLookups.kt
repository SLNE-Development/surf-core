package dev.slne.surf.core.api.command

import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.server.CommonSurfServer
import java.util.*
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import org.jetbrains.annotations.ApiStatus

/**
 * The platform-neutral part of the command arguments of `surf-core-api-paper`, `-velocity` and
 * `-minestom` (`PlayerArgument`, `OfflinePlayerArgument`, `Surf*ServerArgument`,
 * `PermissionSurfServerArgument`): which names are suggested and which values are accepted. The
 * platform modules only bind it to their CommandAPI flavour, so the arguments behave the same on
 * every platform.
 *
 * Not meant for plugins; use the argument classes of your platform.
 */
@ApiStatus.Internal
object CommandArgumentLookups {
    /** The most names an argument suggests at once. */
    const val SUGGESTION_LIMIT = 500

    /** Lets a sender pick every server in a `PermissionSurfServerArgument`. */
    const val ALL_SERVERS_PERMISSION = "surf.core.server.*"

    /** The online players [viewer] may see whose name starts with [input] (case-insensitive). */
    fun onlinePlayerSuggestions(viewer: PlayerViewer, input: String): List<String> =
        SurfCoreApi.onlinePlayers(viewer).mapNotNull { player ->
            player.name?.takeIf { it.startsWith(input, ignoreCase = true) }
        }

    /**
     * The names suggested for an offline player: the online players [viewer] may see first, then
     * the known player names, at most [limit] in total and each name once. A vanished player the
     * viewer may not see only appears among the known names, exactly like an offline player.
     */
    fun offlinePlayerSuggestions(viewer: PlayerViewer, input: String, limit: Int = SUGGESTION_LIMIT): List<String> {
        val suggestions = ArrayList<String>()
        val onlineNames = TreeSet(String.CASE_INSENSITIVE_ORDER)

        for (player in SurfCoreApi.onlinePlayers(viewer)) {
            if (suggestions.size >= limit) break
            val name = player.name ?: continue
            if (!name.startsWith(input, ignoreCase = true)) continue
            suggestions += name
            onlineNames += name
        }

        val remaining = limit - suggestions.size
        if (remaining > 0) {
            for (name in SurfCoreApi.knownPlayerNames(input, remaining + onlineNames.size)) {
                if (suggestions.size >= limit) break
                if (name in onlineNames) continue
                suggestions += name
            }
        }
        return suggestions
    }

    private val lookupScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("OfflinePlayerArgument"))

    /**
     * The lookup an `OfflinePlayerArgument` hands to the command: [SurfCoreApi.player] for [name],
     * started only when the command awaits it (so a command that never needs the player causes no
     * network call). A failure of the lookup is thrown by `await()`; nothing is logged elsewhere,
     * so a command that does not await never learns about it.
     */
    fun lookupOfflinePlayer(name: String): Deferred<SurfPlayer?> =
        lookupScope.async(start = CoroutineStart.LAZY) { SurfCoreApi.player(name) }

    /** The names of all backend servers. */
    fun backendServerNames(): List<String> = SurfCoreApi.getServers().filter { it.isBackend() }.map { it.name }

    /** The names of all proxies. */
    fun proxyServerNames(): List<String> = SurfCoreApi.getProxies().map { it.name }

    /** The names of all servers, backends and proxies. */
    fun serverNames(): List<String> = SurfCoreApi.getCommonServers().map { it.name }

    /** The permission that lets a sender pick [server]: `surf.core.server.<name>`. */
    fun serverPermission(server: CommonSurfServer): String = "surf.core.server.${server.name}"

    /**
     * Whether a sender with [hasPermission] may pick [server]: its [permissionOf] (on Paper the
     * registered Bukkit permission of the same name) or [ALL_SERVERS_PERMISSION].
     */
    fun mayPick(
        server: CommonSurfServer,
        hasPermission: (String) -> Boolean,
        permissionOf: (CommonSurfServer) -> String = ::serverPermission,
    ): Boolean = hasPermission(permissionOf(server)) || hasPermission(ALL_SERVERS_PERMISSION)

    /** The names of the servers a sender with [hasPermission] may pick, see [mayPick]. */
    fun permittedServerNames(
        hasPermission: (String) -> Boolean,
        permissionOf: (CommonSurfServer) -> String = ::serverPermission,
    ): List<String> = SurfCoreApi.getCommonServers().filter { mayPick(it, hasPermission, permissionOf) }.map { it.name }

    /** The server named [name] if a sender with [hasPermission] may pick it, see [mayPick]. */
    fun permittedServer(
        name: String,
        hasPermission: (String) -> Boolean,
        permissionOf: (CommonSurfServer) -> String = ::serverPermission,
    ): CommonSurfServer? = SurfCoreApi.getCommonServerByName(name)?.takeIf { mayPick(it, hasPermission, permissionOf) }
}
