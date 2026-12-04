package dev.slne.surf.core.core.client.server

import com.google.auto.service.AutoService
import dev.slne.surf.api.core.util.freeze
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.api.core.util.toObjectSet
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.SurfCoreClient
import dev.slne.surf.core.core.common.coreRedisKey
import dev.slne.surf.core.core.common.server.ProxyRegistration
import dev.slne.surf.core.core.common.server.ServerLiveness
import dev.slne.surf.core.core.common.server.ServerRegistration
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.remote.ExecuteCommandServerRequest
import dev.slne.surf.core.core.common.server.remote.ShutdownServerRequest
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import java.util.concurrent.atomic.AtomicReference
import net.kyori.adventure.text.Component
import dev.slne.surf.core.core.common.server.ServerData
import dev.slne.surf.core.core.common.server.SurfServerData
import dev.slne.surf.core.core.common.server.SurfProxyServerData

@AutoService(SurfServerService::class)
class SurfServerServiceImpl : SurfServerService {
    private val backends =
        SurfCoreClient.redisApi.createSyncMap<String, ServerRegistration>(coreRedisKey("server", "backend-registry"))
    private val proxies =
        SurfCoreClient.redisApi.createSyncMap<String, ProxyRegistration>(coreRedisKey("server", "proxy-registry"))

    private val own = AtomicReference<ServerData?>()

    private fun now() = System.currentTimeMillis()

    private fun aliveServers(): List<SurfServer> {
        val now = now()
        return backends.snapshot().values.filter { ServerLiveness.isAlive(it.heartbeatAt, now) }.map { it.server }
    }

    private fun aliveProxies(): List<SurfProxyServer> {
        val now = now()
        return proxies.snapshot().values.filter { ServerLiveness.isAlive(it.heartbeatAt, now) }.map { it.proxy }
    }

    override val servers: ObjectSet<SurfServer> get() = aliveServers().toObjectSet()
    override val proxyServers: ObjectSet<SurfProxyServer> get() = aliveProxies().toObjectSet()

    override val ownServer: ServerData? get() = own.get()

    override fun registerOwn(server: ServerData) {
        own.set(server)
        write(server)
    }

    override fun updateOwn(transform: (ServerData) -> ServerData) {
        val updated = own.updateAndGet { it?.let(transform) } ?: return
        write(updated)
    }

    override suspend fun updateOwnAndAwait(transform: (ServerData) -> ServerData) {
        val updated = own.updateAndGet { it?.let(transform) } ?: return
        when (updated) {
            is SurfProxyServerData -> proxies.putAndAwait(updated.name, ProxyRegistration(updated, now()))
            is SurfServerData -> backends.putAndAwait(updated.name, ServerRegistration(updated, now()))
        }
    }

    override fun heartbeat() {
        own.get()?.let(::write)
    }

    override suspend fun unregisterOwnAndAwait() {
        when (val server = own.getAndSet(null) ?: return) {
            is SurfProxyServerData -> proxies.removeAndAwait(server.name)
            is SurfServerData -> backends.removeAndAwait(server.name)
        }
    }

    private fun write(server: ServerData) {
        when (server) {
            is SurfProxyServerData -> proxies.put(server.name, ProxyRegistration(server, now()))
            is SurfServerData -> backends.put(server.name, ServerRegistration(server, now()))
        }
    }

    override fun heartbeats(): Map<String, Long> = buildMap {
        backends.snapshot().forEach { (name, registration) -> put(name, registration.heartbeatAt) }
        proxies.snapshot().forEach { (name, registration) -> put(name, registration.heartbeatAt) }
    }

    override fun removeEntry(name: String) {
        if (name == own.get()?.name) return
        backends.remove(name)
        proxies.remove(name)
    }

    override suspend fun shutdown(commonSurfServer: CommonSurfServer, reason: Component?) =
        ShutdownServerRequest.createRequest(commonSurfServer, reason).status

    override suspend fun executeCommand(
        commonSurfServer: CommonSurfServer,
        command: String
    ) = ExecuteCommandServerRequest.createRequest(commonSurfServer, command).status

    override fun getServerByName(name: String): SurfServer? =
        backends[name]?.takeIf { ServerLiveness.isAlive(it.heartbeatAt, now()) }?.server

    override fun getProxyServerByName(name: String): SurfProxyServer? =
        proxies[name]?.takeIf { ServerLiveness.isAlive(it.heartbeatAt, now()) }?.proxy

    override fun getServerByCategory(category: String): ObjectSet<SurfServer> {
        val matches = mutableObjectSetOf<SurfServer>()
        aliveServers().filterTo(matches) { it.category == category }
        return matches.freeze()
    }

    override fun getProxyServerByCategory(category: String): ObjectSet<SurfProxyServer> {
        val matches = mutableObjectSetOf<SurfProxyServer>()
        aliveProxies().filterTo(matches) { it.category == category }
        return matches.freeze()
    }

    override fun getServerByUuid(uuid: UUID): CommonSurfServer? =
        aliveServers().firstOrNull { it.uuid == uuid } ?: aliveProxies().firstOrNull { it.uuid == uuid }
}
