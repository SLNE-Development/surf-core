package dev.slne.surf.core.core.client.player

import dev.slne.surf.core.api.event.SurfPlayerConnectEvent
import dev.slne.surf.core.api.event.SurfPlayerDisconnectEvent
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.player.rpc.playerRpcService
import dev.slne.surf.core.core.common.event.SurfEventBus
import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.player.rpc.PlayerJoin
import java.time.OffsetDateTime
import java.util.*

/**
 * Opens and closes the network session of a player: done by the proxy on login and disconnect,
 * or by a standalone Paper server (no proxy) on join and quit.
 */
object PlayerSessionLifecycle {

    /**
     * Records the join with the microservice (player record and histories), stores the new
     * [PlayerSession] in the shared map and fires [SurfPlayerConnectEvent] network-wide.
     *
     * @param beforeStore runs with the new session right before it is stored, so the caller can
     *   track it locally (and clean it up) even if storing is interrupted
     */
    suspend fun connect(
        uuid: UUID,
        name: String,
        ipAddress: String?,
        textureValue: String?,
        textureSignature: String?,
        server: String?,
        proxy: String?,
        transferred: Boolean,
        beforeStore: (PlayerSession) -> Unit = {},
    ): PlayerSession {
        val now = OffsetDateTime.now()
        val record = playerRpcService.recordJoin(
            PlayerJoin(uuid, name, ipAddress, textureValue, textureSignature, server, proxy)
        )

        val session = PlayerSession(
            uuid = uuid,
            name = name,
            sessionId = UUID.randomUUID(),
            connectedSince = now,
            firstSeen = record.firstSeen ?: now,
            currentServerName = server,
            currentProxyName = proxy,
            ipAddress = ipAddress,
            transferred = transferred,
        )

        beforeStore(session)
        PlayerSessionService.put(session)
        SurfEventBus.fire(SurfPlayerConnectEvent(SurfPlayer(uuid), name))
        return session
    }

    /**
     * Moves [current] to the backend server [server]. If Redis lost the session or holds a diverged
     * copy of it, it is stored again; `null` if another connection of the player replaced it.
     */
    suspend fun switchServer(current: PlayerSession, server: String): PlayerSession? {
        val updated = current.copy(currentServerName = server)
        return updated.takeIf { PlayerSessionService.replace(current, updated) || PlayerSessionService.reassert(updated) }
    }

    /**
     * Fires [SurfPlayerDisconnectEvent], removes [session] from the shared map (unless a newer
     * session replaced it) and records the leave with the microservice.
     *
     * @return whether [session] was still the stored session and got removed
     */
    suspend fun disconnect(session: PlayerSession): Boolean {
        SurfEventBus.fire(
            SurfPlayerDisconnectEvent(SurfPlayer(session.uuid), session.name, session.currentServerName)
        )
        val removed = PlayerSessionService.remove(session)
        playerRpcService.recordLeave(session.uuid, session.currentServerName, session.currentProxyName)
        return removed
    }
}
