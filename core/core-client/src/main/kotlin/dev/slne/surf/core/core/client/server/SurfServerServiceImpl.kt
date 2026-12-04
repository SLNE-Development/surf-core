package dev.slne.surf.core.core.client.server

import com.google.auto.service.AutoService
import dev.slne.surf.api.core.util.freeze
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.api.core.util.toObjectSet
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.remote.ExecuteCommandServerRequest
import dev.slne.surf.core.core.common.server.remote.ShutdownServerRequest
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import net.kyori.adventure.text.Component

@AutoService(SurfServerService::class)
class SurfServerServiceImpl : SurfServerService {
    private val _servers =
        SurfCoreClient.redisApi.createSyncMap<String, SurfServer>(coreRedisKey("server", "servers"))
    private val _proxies =
        SurfCoreClient.redisApi.createSyncMap<String, SurfProxyServer>(coreRedisKey("server", "proxies"))

    override val servers get() = _servers.snapshot().values.toObjectSet()
    override val proxyServers: ObjectSet<SurfProxyServer> get() = _proxies.snapshot().values.toObjectSet()

    override fun addServer(server: CommonSurfServer) {
        when (server) {
            is SurfProxyServer -> _proxies.put(server.name, server)
            is SurfServer -> _servers.put(server.name, server)
        }
    }

    override fun removeServer(server: CommonSurfServer) {
        when (server) {
            is SurfProxyServer -> _proxies.remove(server.name)
            is SurfServer -> _servers.remove(server.name)
        }
    }

    override suspend fun removeServerAndAwait(server: CommonSurfServer) {
        when (server) {
            is SurfProxyServer -> _proxies.removeAndAwait(server.name)
            is SurfServer -> _servers.removeAndAwait(server.name)
        }
    }

    override fun changeState(
        commonSurfServer: CommonSurfServer,
        state: SurfServerState
    ) {
        when (val updated = withState(commonSurfServer, state)) {
            is SurfProxyServer -> _proxies.put(updated.name, updated)
            is SurfServer -> _servers.put(updated.name, updated)
        }
    }

    override suspend fun changeStateAndAwait(commonSurfServer: CommonSurfServer, state: SurfServerState) {
        when (val updated = withState(commonSurfServer, state)) {
            is SurfProxyServer -> _proxies.putAndAwait(updated.name, updated)
            is SurfServer -> _servers.putAndAwait(updated.name, updated)
        }
    }

    /** The registry entry of [commonSurfServer] with [state]. */
    private fun withState(commonSurfServer: CommonSurfServer, state: SurfServerState): CommonSurfServer {
        val server = when (commonSurfServer) {
            is SurfProxyServer -> _proxies[commonSurfServer.name]
            is SurfServer -> _servers[commonSurfServer.name]
        } ?: error("Server ${commonSurfServer.name} not found")

        return when (server) {
            is SurfProxyServer -> server.copy(state = state)
            is SurfServer -> server.copy(state = state)
        }
    }

    override suspend fun shutdown(commonSurfServer: CommonSurfServer, reason: Component?) =
        ShutdownServerRequest.createRequest(commonSurfServer, reason).status

    override suspend fun executeCommand(
        commonSurfServer: CommonSurfServer,
        command: String
    ) = ExecuteCommandServerRequest.createRequest(commonSurfServer, command).status

    override fun getServerByName(name: String) = _servers[name]
    override fun getProxyServerByName(name: String) = _proxies[name]

    override fun getServerByCategory(category: String): ObjectSet<SurfServer> {
        val matches = mutableObjectSetOf<SurfServer>()

        for (server in _servers.snapshot().values) {
            if (server.category == category) {
                matches.add(server)
            }
        }

        return matches.freeze()
    }

    override fun getProxyServerByCategory(category: String): ObjectSet<SurfProxyServer> {
        val matches = mutableObjectSetOf<SurfProxyServer>()

        for (proxy in _proxies.snapshot().values) {
            if (proxy.category == category) {
                matches.add(proxy)
            }
        }

        return matches.freeze()
    }

    override fun getServerByUuid(uuid: UUID): CommonSurfServer? {
        for (server in _servers.snapshot().values) {
            if (server.uuid == uuid) {
                return server
            }
        }

        return null
    }
}
