package dev.slne.surf.core.core.common.monitoring

import io.micrometer.core.instrument.Tags
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap

/**
 * The metrics of surf-core's features (docs/monitoring.md). Defined here so feature code only
 * needs one-line calls; every function is a cheap no-op while monitoring is off.
 */
object FeatureMetrics {
    private val queueLengths = ConcurrentHashMap<String, () -> Number?>()

    // ---- queue ---------------------------------------------------------------------------------

    /** Players waiting in the queue of [queue] (the target server), read on every scrape. */
    fun queueLength(queue: String, length: () -> Number?) {
        if (queueLengths.putIfAbsent(queue, length) == null) {
            SurfMetrics.gauge("queue.length", Tags.of("queue", queue)) { queueLengths[queue]?.invoke() }
        } else {
            queueLengths[queue] = length
        }
    }

    /** A transfer out of the queue of [queue] finished with [result] (`success`, `failure`, …). */
    fun queueTransfer(queue: String, result: String) =
        SurfMetrics.counter("queue.transfers", Tags.of("queue", queue, "result", result)).increment()

    /** A player waited [waited] in the queue of [queue] before being transferred. */
    fun queueWait(queue: String, waited: Duration) =
        SurfMetrics.timer("queue.wait", Tags.of("queue", queue)).record(waited)

    // ---- chat ----------------------------------------------------------------------------------

    fun chatMessage() = SurfMetrics.counter("chat.messages").increment()
    fun chatModerated() = SurfMetrics.counter("chat.messages.moderated").increment()
    fun chatBlocked(reason: String) =
        SurfMetrics.counter("chat.messages.blocked", Tags.of("reason", reason)).increment()

    // ---- friends and clans ---------------------------------------------------------------------

    /** A friend action ([action]: `request`, `accept`, `deny`, `remove`, …). */
    fun friendAction(action: String) =
        SurfMetrics.counter("friend.actions", Tags.of("action", action)).increment()

    /** A clan action ([action]: `create`, `invite`, `join`, `leave`, `kick`, `disband`, …). */
    fun clanAction(action: String) =
        SurfMetrics.counter("clan.actions", Tags.of("action", action)).increment()

    /**
     * Friend and clan actions as the microservice sees them: a successful call of one of these RPC
     * methods (service simple name and method) is one action. Kept here so the feature code needs
     * no hook at all.
     */
    private val RPC_ACTIONS: Map<String, Pair<String, String>> = mapOf(
        "FriendsRpcService.createFriendRequest" to ("friend" to "request"),
        "FriendsRpcService.revokeFriendRequest" to ("friend" to "revoke"),
        "FriendsRpcService.answerFriendRequest" to ("friend" to "answer"),
        "FriendsRpcService.deleteFriendship" to ("friend" to "remove"),
        "ClanRpcService.createClan" to ("clan" to "create"),
        "ClanRpcService.deleteClan" to ("clan" to "disband"),
        "ClanInviteRpcService.createInvite" to ("clan" to "invite"),
        "ClanInviteRpcService.acceptInvite" to ("clan" to "join"),
        "ClanMemberRpcService.deleteMember" to ("clan" to "leave"),
        "ClanMemberRpcService.updateMemberRole" to ("clan" to "role"),
    )

    /** Counts [service].[method] as a friend or clan action if it is one. */
    internal fun rpcHandled(service: String, method: String) {
        val (feature, action) = RPC_ACTIONS["$service.$method"] ?: return
        if (feature == "friend") friendAction(action) else clanAction(action)
    }

    // ---- vanish --------------------------------------------------------------------------------

    /** Vanished players on this server, read on every scrape. */
    fun vanishedPlayers(count: () -> Number) = SurfMetrics.gauge("vanished.players", value = count)

    // ---- essentials ----------------------------------------------------------------------------

    /** An essentials command ran ([command]: its name, never its arguments). */
    fun essentialsCommand(command: String) =
        SurfMetrics.counter("essentials.commands", Tags.of("command", command.lowercase())).increment()
}
