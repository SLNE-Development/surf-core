package dev.slne.surf.core.core.common.server

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import net.kyori.adventure.text.Component
import org.jetbrains.annotations.UnmodifiableView

private val service = requiredService<SurfServerService>()

/**
 * The registry of the servers and proxies running in the network, shared through Redis.
 *
 * Every read leaves out entries without a fresh heartbeat ([ServerLiveness]), so a crashed server
 * disappears from the lists within [ServerLiveness.OFFLINE_AFTER] instead of staying `RUNNING`.
 * This process's own entry ([ownServer]) is kept locally and written by [heartbeat]; it is never
 * read back from Redis.
 */
interface SurfServerService {
    /** The alive backend servers. */
    val servers: @UnmodifiableView ObjectSet<SurfServer>

    /** The alive proxies. */
    val proxyServers: @UnmodifiableView ObjectSet<SurfProxyServer>

    /** This process's own entry, `null` before [registerOwn] and after [unregisterOwnAndAwait]. */
    val ownServer: CommonSurfServer?

    /** Sets [server] as this process's own entry and writes it (with a fresh heartbeat). */
    fun registerOwn(server: CommonSurfServer)

    /** Replaces the own entry by [transform] of it and writes it; nothing if there is none. */
    fun updateOwn(transform: (CommonSurfServer) -> CommonSurfServer)

    /** [updateOwn], returning once Redis has the change (for the shutdown path). */
    suspend fun updateOwnAndAwait(transform: (CommonSurfServer) -> CommonSurfServer)

    /** Rewrites the own entry with a fresh heartbeat (idempotent, also restores a lost entry). */
    fun heartbeat()

    /** Removes the own entry, returning once Redis has the change; stops [heartbeat] writing it. */
    suspend fun unregisterOwnAndAwait()

    /**
     * The heartbeat (epoch milliseconds) of every registered server and proxy by name, alive or
     * not; for the reaper.
     */
    fun heartbeats(): Map<String, Long>

    /** Removes the entries of [name] (backend and proxy) from the registry; for the reaper. */
    fun removeEntry(name: String)

    suspend fun shutdown(commonSurfServer: CommonSurfServer, reason: Component?): Boolean
    suspend fun executeCommand(commonSurfServer: CommonSurfServer, command: String): Boolean

    fun getServerByName(name: String): SurfServer?
    fun getServerByUuid(uuid: UUID): CommonSurfServer?
    fun getServerByCategory(category: String): ObjectSet<SurfServer>
    fun getProxyServerByName(name: String): SurfProxyServer?
    fun getProxyServerByCategory(category: String): ObjectSet<SurfProxyServer>

    companion object : SurfServerService by service {
        val INSTANCE get() = service
    }
}
