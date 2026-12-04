package dev.slne.surf.core.core.client.server

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.KnownSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.rpc.ServerCatalogEntry
import dev.slne.surf.core.core.common.server.rpc.ServerCatalogRpcService
import dev.slne.surf.core.core.common.util.rethrowIfCancelled
import dev.slne.surf.monitoring.metrics.timed
import kotlinx.coroutines.CompletableDeferred

/**
 * The client side of the persistent server catalog (API-03): registers this server and answers
 * lookups of servers that are not running.
 */
object ServerCatalog {
    private val log = logger()
    private val rpc by lazy { SurfCoreClient.rabbitApi.createRpcService<ServerCatalogRpcService>().timed() }

    /**
     * Records [server] as running now (and maps its legacy playtime rows); `false` if the
     * microservice could not be reached. Never throws: the server starts without it and
     * [ServerHeartbeat] retries.
     */
    suspend fun register(server: CommonSurfServer): Boolean = try {
        rpc.saveServer(server.name, server.displayName, server.category, server is SurfProxyServer)
        registered.complete(Unit)
        true
    } catch (e: Exception) {
        rethrowIfCancelled(e)
        log.atWarning().log("Could not register %s in the server catalog (retrying): %s", server.name, e.toString())
        false
    }

    private val registered = CompletableDeferred<Unit>()

    /**
     * Waits until this server was registered in the catalog once, which also mapped its legacy
     * playtime rows to its name (SPV-04). Playtime loads that count per server wait for it, or a
     * player who joined before the mapping would be counted (and paid) from zero and paid the old
     * playtime again after the next join.
     */
    suspend fun awaitRegistered() = registered.await()

    suspend fun find(name: String): KnownSurfServer? = rpc.findServer(name)?.toKnown()

    suspend fun findAll(): List<KnownSurfServer> = rpc.findServers().map { it.toKnown() }

    /**
     * Resolves server names to display names for rendering: the running server first, then the
     * catalog (read once per call of this function), else the name itself (e.g. playtime rows of a
     * display name no server uses any more, which are their own display name).
     */
    suspend fun displayNames(): (String) -> String {
        val catalog = try {
            rpc.findServers().associate { it.name to it.displayName }
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            emptyMap()
        }
        return { name ->
            SurfServerService.getServerByName(name)?.displayName
                ?: SurfServerService.getProxyServerByName(name)?.displayName
                ?: catalog[name]
                ?: name
        }
    }

    private fun ServerCatalogEntry.toKnown() =
        KnownSurfServer(name, displayName, category, proxy, firstSeen, lastSeen)
}
