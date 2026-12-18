package dev.slne.surf.core.velocity.player

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.proxy.Player
import com.velocitypowered.api.scheduler.ScheduledTask
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.core.client.player.reassert
import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.velocity.core.proxy
import dev.slne.surf.core.velocity.plugin
import java.util.*
import java.util.concurrent.TimeUnit
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.sync.Mutex

val surfPlayerSyncTask = SurfPlayerSyncTask()

/**
 * Repairs the shared sessions of this proxy once a minute, and when a server asks for it: stores
 * the session of every connected player again if Redis lost it, updates its proxy and server, and
 * removes sessions that name this proxy but belong to no open connection.
 */
class SurfPlayerSyncTask {
    private var task: ScheduledTask? = null
    private val running = Mutex()

    fun start() {
        task = proxy.scheduler
            .buildTask(plugin, Runnable { syncPlayers() })
            .delay(1L, TimeUnit.MINUTES)
            .repeat(1L, TimeUnit.MINUTES)
            .schedule()
    }

    fun stop() {
        task?.cancel()
        task = null
    }

    fun syncPlayers() {
        plugin.container.launch {
            // Several servers may ask at once after Redis lost its data; one run repairs everyone.
            if (!running.tryLock()) return@launch
            try {
                val currentProxyName = SurfProxyServer.current().name
                for (player in proxy.allPlayers) {
                    repairSession(player, currentProxyName)
                }
                removeStaleSessions(currentProxyName)
            } finally {
                running.unlock()
            }
        }
    }

    private suspend fun repairSession(player: Player, currentProxyName: String) {
        if (!player.isActive) return
        val current = VelocityPlayerSessionRegistry[player] ?: return

        val serverName = player.currentServer.getOrNull()?.serverInfo?.name
        val updated = current.copy(
            currentProxyName = currentProxyName,
            currentServerName = serverName ?: current.currentServerName,
        )

        if (!PlayerSessionService.reassert(updated)) return
        VelocityPlayerSessionRegistry.replace(player, current, updated)

        // Disconnected meanwhile: the disconnect may have run before the session was stored again.
        if (VelocityPlayerSessionRegistry[player] == null) {
            PlayerSessionService.remove(updated)
        }
    }

    private suspend fun removeStaleSessions(currentProxyName: String) {
        // In this order: a session is registered before it is stored, so the registry read
        // afterwards knows the owner of every session in the snapshot that still has one.
        val sessions = PlayerSessionService.sessions
        val owned = VelocityPlayerSessionRegistry.activeSessionIds()

        for (session in staleSessions(sessions, currentProxyName, owned)) {
            if (!PlayerSessionService.remove(session)) {
                continue
            }

            plugin.logger.info(
                "Found invalid player ${session.uuid} (${session.name}), invalidating cache"
            )
        }
    }
}

/** The [sessions] that name [proxyName] as their proxy but are not among its [owned] session ids. */
internal fun staleSessions(
    sessions: Collection<PlayerSession>,
    proxyName: String,
    owned: Set<UUID>,
): List<PlayerSession> = sessions.filter { it.currentProxyName == proxyName && it.sessionId !in owned }
