package dev.slne.surf.core.core.client.player

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.player.rpc.playerRpcService
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.player.PlayerSession
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.player.rpc.PlayerJoin
import dev.slne.surf.core.core.common.player.rpc.PlayerRecord
import dev.slne.surf.core.core.common.player.redis.PlayerNetworkJoinRedisEvent
import dev.slne.surf.core.core.common.player.redis.PlayerNetworkQuitRedisEvent
import dev.slne.surf.core.core.common.player.redis.PlayerServerSwitchRedisEvent
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.util.rethrowIfCancelled
import dev.slne.surf.redis.event.RedisEvent
import java.time.OffsetDateTime
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Opens, moves and closes the network session of a player: done by the proxy on login, server
 * switch and disconnect, or by a standalone Paper server (no proxy) on join and quit.
 *
 * It is the only place that announces the network presence events
 * (`dev.slne.surf.core.api.player.event`), and it announces each one only after the matching
 * compare-and-set on the shared session succeeded:
 *
 * - the join when the player arrived on their first server ([arrive], or [connect] when the
 *   server is known right away), not at login;
 * - a switch when an announced player arrived on another server;
 * - the leave when an announced session was removed by [disconnect], or replaced by a newer
 *   session of the same player in [connect] (re-login, proxy transfer). Removing an outdated session
 *   later announces nothing, so each join is followed by exactly one leave.
 */
object PlayerSessionLifecycle {
    private val log = logger()

    /** The shared sessions; replaced in tests. */
    internal var sessions: () -> PlayerSessionService = { PlayerSessionService }

    /** Records the join with the microservice; replaced in tests. */
    internal var joinRecorder: suspend (PlayerJoin) -> PlayerRecord = {
        playerRpcService.recordJoin(it)
    }

    /** Publishes the wire events; replaced in tests. */
    internal var publisher: (RedisEvent) -> Unit = { CoreInstance.redisApi.publishEvent(it) }

    /** The group (category) of a server; replaced in tests. */
    internal var groupOf: (String) -> String? = { SurfServerService.getServerByName(it)?.category }

    /** How long [disconnect] waits for the leave record; replaced in tests. */
    internal var leaveRecordTimeout: Duration = 5.seconds

    /** Records the leave with the microservice; replaced in tests. */
    internal var leaveRecorder: suspend (PlayerSession) -> Unit = {
        playerRpcService.recordLeave(it.uuid, it.currentServerName, it.currentProxyName)
    }

    /**
     * Records the join with the microservice (player record and histories) and stores the new
     * [PlayerSession] in the shared map. If [server] is known already (standalone Paper), the
     * player has arrived and the join is announced; otherwise [arrive] announces it.
     *
     * If the store held an announced session of an earlier connection (the old proxy has not
     * removed it yet), its leave is announced here, before the new join: the old proxy's
     * [disconnect] will find it replaced and announce nothing.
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
        val record = joinRecorder(PlayerJoin(uuid, name, ipAddress, textureValue, textureSignature, server, proxy))

        val session = PlayerSession(
            uuid = uuid,
            name = name,
            sessionId = UUID.randomUUID(),
            connectedSince = now,
            firstSeen = record.firstSeen ?: now,
            currentServerName = server,
            currentGroup = server?.let(groupOf),
            currentProxyName = proxy,
            ipAddress = ipAddress,
            transferred = transferred,
            announced = server != null,
        )

        beforeStore(session)
        val replaced = sessions().put(session)
        if (replaced != null && replaced.sessionId != session.sessionId) announceSuperseded(replaced)
        if (server != null) announceJoin(session, server)
        return session
    }

    /**
     * Writes [server] into [current] without announcing anything (the server a proxy chose but the
     * player has not reached yet). If Redis lost the session or holds a diverged copy of it, it is
     * stored again; `null` if another connection of the player replaced it.
     */
    suspend fun switchServer(current: PlayerSession, server: String): PlayerSession? {
        val updated = onServer(current, server)
        return updated.takeIf { sessions().replace(current, updated) || sessions().reassert(updated) }
    }

    /**
     * The player of [current] arrived on [server], coming from [from] (`null` for the first server
     * of the connection). Stores the change and announces the join (first arrival) or the switch;
     * `null` if [current] is no longer the stored session (nothing is announced then).
     */
    suspend fun arrive(current: PlayerSession, server: String, from: String?): PlayerSession? {
        val updated = onServer(current, server).copy(announced = true)
        if (updated != current && !sessions().replace(current, updated)) return null

        when {
            !current.announced -> announceJoin(updated, server)
            from != null && from != server -> publish(
                PlayerServerSwitchRedisEvent(
                    uuid = updated.uuid,
                    name = updated.name,
                    sessionId = updated.sessionId,
                    from = from,
                    fromGroup = groupOfStored(current, from),
                    to = server,
                    toGroup = updated.currentGroup,
                )
            )
        }
        return updated
    }

    /**
     * Removes [session] from the shared map unless a newer session replaced it (then [connect]
     * announced its leave already). Only if it was removed, the leave is announced (if the join
     * was) and then recorded with the microservice, waiting at most [leaveRecordTimeout] for it, so
     * a slow or absent microservice never holds up the caller (the heartbeat's reaping, a proxy
     * start); a failure of either is logged and does not undo the removal.
     *
     * @return whether [session] was still the stored session and got removed
     */
    suspend fun disconnect(session: PlayerSession): Boolean {
        if (!sessions().remove(session)) return false

        // announced first: the announcement must not wait for (or be lost with) the record
        if (session.announced) publishQuit(session)

        try {
            // withTimeoutOrNull: a plain withTimeout would throw a CancellationException here
            withTimeoutOrNull(leaveRecordTimeout) { leaveRecorder(session) }
                ?: log.atWarning().log("Gave up recording the leave of %s after %s", session.uuid, leaveRecordTimeout)
        } catch (e: Exception) {
            rethrowIfCancelled(e)
            log.atWarning().withCause(e).log("Failed to record the leave of %s", session.uuid)
        }
        return true
    }

    /**
     * Announces the leave of [replaced], a session a newer connection of the player replaced. Its
     * leave is not recorded with the microservice: the player has not left, and the new join was
     * recorded already (a leave record would overwrite their latest proxy and server with the old).
     */
    private fun announceSuperseded(replaced: PlayerSession) {
        if (replaced.announced) publishQuit(replaced)
    }

    private fun publishQuit(session: PlayerSession) = publish(
        PlayerNetworkQuitRedisEvent(
            uuid = session.uuid,
            name = session.name,
            sessionId = session.sessionId,
            proxy = session.currentProxyName,
            lastServer = session.currentServerName,
            lastGroup = session.currentServerName?.let { groupOfStored(session, it) },
        )
    )

    private fun announceJoin(session: PlayerSession, server: String) = publish(
        PlayerNetworkJoinRedisEvent(
            uuid = session.uuid,
            name = session.name,
            sessionId = session.sessionId,
            proxy = session.currentProxyName,
            server = server,
            group = groupOfStored(session, server),
            transferred = session.transferred,
        )
    )

    /**
     * [session] on [server], with the group of [server] resolved now (while the server is still
     * known); [session] itself if it is on [server] already.
     */
    fun onServer(session: PlayerSession, server: String): PlayerSession =
        if (session.currentServerName == server && session.currentGroup != null) session
        else session.copy(currentServerName = server, currentGroup = groupOf(server))

    /**
     * The group of [server] as stored in [session] when the player got there, so a server that
     * stopped since still has its group; resolved from the live registry only if [session] does not
     * know it.
     */
    private fun groupOfStored(session: PlayerSession, server: String): String? =
        session.currentGroup?.takeIf { session.currentServerName == server } ?: groupOf(server)

    private fun publish(event: RedisEvent) {
        try {
            publisher(event)
        } catch (e: Exception) {
            // Redis down: the session change is stored (or will be repaired); only the
            // announcement is lost.
            log.atWarning().withCause(e).log("Failed to publish %s", event::class.simpleName)
        }
    }
}
