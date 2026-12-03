package dev.slne.surf.core.core.common.server

import dev.slne.surf.api.core.util.requiredService
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.api.server.state.SurfServerState
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import net.kyori.adventure.text.Component
import org.jetbrains.annotations.UnmodifiableView

private val service = requiredService<SurfServerService>()

interface SurfServerService {
    val servers: @UnmodifiableView ObjectSet<SurfServer>
    val proxyServers: @UnmodifiableView ObjectSet<SurfProxyServer>

    fun addServer(server: CommonSurfServer)
    fun removeServer(server: CommonSurfServer)
    fun changeState(commonSurfServer: CommonSurfServer, state: SurfServerState)

    /** [removeServer], returning once Redis has the change (for the shutdown path). */
    suspend fun removeServerAndAwait(server: CommonSurfServer)

    /** [changeState], returning once Redis has the change (for the shutdown path). */
    suspend fun changeStateAndAwait(commonSurfServer: CommonSurfServer, state: SurfServerState)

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