package dev.slne.surf.core.core.client.network

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.api.core.messages.joinToComponentNewLine
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.player.SurfTeleportResult
import dev.slne.surf.core.api.server.CommonSurfServer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.transfer.TransferMessages
import dev.slne.surf.core.core.common.CoreInstance
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import dev.slne.surf.core.core.common.player.nameOrUuid
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.core.common.server.redis.SurfServerChangeMaxPlayersRedisEvent
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component
import dev.slne.surf.core.core.common.server.toData

/**
 * The network actions of `/surfcore network …` on Paper and Minestom (the former `/nlist`,
 * `/ninfo`, `/nsend`, `/nserver`, `/nmaxplayers`, `/lastseen`, `/nbroadcast`, `/ntp`). Every
 * answer is rendered in the language of the receiving audience; the platforms only parse the
 * arguments.
 */
object NetworkCommands {
    private val berlinZone = ZoneId.of("Europe/Berlin")

    /** The line prefix of the lists inside messages. */
    private val INFO_PREFIX = buildText { appendInfoPrefix() }

    /** A player name in a list, in the variable value colour. */
    private fun playerName(name: String) = buildText { variableValue(name) }

    /** The text shown where a server, proxy or address is not known, in [language]. */
    private fun unknown(language: String) = SurfTranslations.translator.raw("common.server.unknown", language)

    // ---- send ----------------------------------------------------------------------------------

    /** Sends [player] to [target] and tells [audience] how it went. */
    suspend fun sendPlayer(audience: Audience, player: SurfPlayer, target: CommonSurfServer) {
        val language = audience.language()
        val failure = connectionFailure(player, target, language)

        if (failure == null) {
            audience.sendTranslated("network.send.player-success", "player" to player.nameOrUuid(), "server" to target.name)
        } else {
            audience.sendTranslated("network.send.player-failed", "player" to player.nameOrUuid(), "reason" to failure)
        }
    }

    /**
     * Sends every one of [players] to [target]; [sourceName] names where they came from (a server
     * name), `null` for the whole network.
     */
    suspend fun sendPlayers(
        audience: Audience,
        players: Collection<SurfPlayer>,
        target: CommonSurfServer,
        sourceName: String?,
    ) {
        val language = audience.language()
        if (players.isEmpty()) {
            audience.sendTranslated("network.send.no-players")
            return
        }

        val results = coroutineScope {
            players.map { player -> async { player to connectionFailure(player, target, language) } }.awaitAll()
        }
        val failed = results.filter { it.second != null }
        if (failed.isEmpty()) {
            val source = sourceName ?: SurfTranslations.translator.raw("network.send.source-network", language)
            audience.sendTranslated(
                "network.send.players-success",
                "count" to results.size, "source" to source, "server" to target.name,
            )
            return
        }

        val reasons = failed.groupBy { it.second }.entries.joinToComponentNewLine(INFO_PREFIX) { (reason, entries) ->
            SurfTranslations.translate(
                language, "network.send.players-failed-entry",
                "reason" to (reason ?: Component.empty()),
                "players" to entries.joinToComponent { playerName(it.first.nameOrUuid()) },
            )
        }
        audience.sendTranslated(
            "network.send.players-failed",
            "failed" to failed.size, "total" to results.size, "reasons" to reasons,
        )
    }

    /** Sends [player] (who is [audience]) to [target], telling them before and after. */
    suspend fun sendSelf(audience: Audience, player: SurfPlayer, target: CommonSurfServer) {
        val language = audience.language()
        val type = if (target is SurfProxyServer) "proxy" else "server"

        audience.sendTranslated("network.send.self-connecting-$type", "server" to target.name)
        val failure = connectionFailure(player, target, language)
        if (failure == null) {
            audience.sendTranslated("network.send.self-success-$type", "server" to target.name)
        } else {
            audience.sendTranslated("network.send.self-failed-$type", "reason" to failure)
        }
    }

    private suspend fun connectionFailure(player: SurfPlayer, target: CommonSurfServer, language: String): Component? =
        when (target) {
            is SurfProxyServer -> TransferMessages.failure(player.send(target), language)
            is SurfServer -> TransferMessages.failure(player.send(target), language)
            else -> error("Unknown server type ${target::class.qualifiedName}")
        }

    // ---- list and info -------------------------------------------------------------------------

    /** Lists the players online in the network that [viewer] may see, grouped by server and proxy. */
    fun list(audience: Audience, viewer: PlayerViewer) {
        val players = PlayerSessionService.sessions
            .filter { SurfCoreApi.canSee(viewer, SurfPlayer(it.uuid)) }
            .sortedBy { it.name.lowercase() }
        if (players.isEmpty()) {
            audience.sendTranslated("network.list.empty")
            return
        }

        val language = audience.language()
        val serverGroups = players.mapNotNull { player -> player.currentServerName?.let { it to player } }
            .groupBy({ it.first }, { it.second })
        val proxyGroups = players.mapNotNull { player -> player.currentProxyName?.let { it to player } }
            .groupBy({ it.first }, { it.second })

        val servers = (serverGroups.entries + proxyGroups.entries).joinToComponentNewLine(INFO_PREFIX) { (server, list) ->
            SurfTranslations.translate(
                language, "network.list.entry",
                "server" to server, "count" to list.size, "players" to list.joinToComponent { playerName(it.name) },
            )
        }
        audience.sendTranslated("network.list.header", "count" to players.size, "servers" to servers)
    }

    /** How many players and servers are online. */
    fun networkInfo(audience: Audience) = audience.sendTranslated(
        "network.info.summary",
        "players" to PlayerSessionService.sessions.size,
        "servers" to SurfServerService.servers.size,
    )

    /**
     * Shows what the network knows about [target]. While [target] is online and visible to
     * [viewer], this includes their current server, proxy and address; otherwise those are shown
     * as unknown, like for an offline player.
     */
    suspend fun playerInfo(audience: Audience, viewer: PlayerViewer, target: SurfPlayer) {
        val language = audience.language()
        val session = PlayerSessionService.find(target.uuid)?.takeIf { SurfCoreApi.canSee(viewer, target) }
        val firstSeen = session?.firstSeen ?: target.firstSeen()
        val lastIp = session?.ipAddress ?: target.ipHistory().getLatestIpAddress()?.hostAddress

        audience.sendTranslated(
            "network.info.player",
            "player" to (session?.name ?: target.lastKnownNameOrUuid()),
            "first-seen" to (firstSeen?.formatDateTime(language) ?: "/"),
            "server" to (session?.currentServerName ?: unknown(language)),
            "proxy" to (session?.currentProxyName ?: unknown(language)),
            "ip" to (lastIp ?: unknown(language)),
        )
    }

    /** Shows [server]'s category, state and players. */
    fun serverInfo(audience: Audience, server: CommonSurfServer) = audience.sendTranslated(
        "network.info.server",
        "server" to server.name,
        "category" to server.category,
        "state" to server.state.toString(),
        "players" to server.playerCount,
        "max" to server.maxPlayers,
    )

    // ---- maxplayers, lastseen, broadcast -------------------------------------------------------

    /** Sets the maximum player count of [server] to [maxPlayers]. */
    fun changeMaxPlayers(audience: Audience, server: CommonSurfServer, maxPlayers: Int) {
        CoreInstance.redisApi.publishEvent(SurfServerChangeMaxPlayersRedisEvent(server.toData(), maxPlayers))
        audience.sendTranslated("network.maxplayers.changed", "server" to server.name, "max" to maxPlayers)
    }

    /**
     * Tells [audience] when [player] was last seen. A player [viewer] may not see (vanished) is
     * answered like an offline player.
     */
    suspend fun lastSeen(audience: Audience, viewer: PlayerViewer, player: SurfPlayer?) {
        if (player == null) {
            audience.sendTranslated(CommandMessages.PLAYER_NOT_FOUND_KEY)
            return
        }
        val name = player.lastKnownName() ?: player.uuid.toString()
        if (player.isOnline && SurfCoreApi.canSee(viewer, player)) {
            audience.sendTranslated("network.lastseen.online", "player" to name)
            return
        }
        // With the viewer: "now" for a hidden online player would reveal them (and tick along).
        val lastSeen = player.lastSeen(viewer)
        if (lastSeen == null) {
            audience.sendTranslated("network.lastseen.never")
            return
        }

        val language = audience.language()
        val translator = SurfTranslations.translator
        val date = DateTimeFormatter.ofPattern(translator.raw("network.lastseen.date-pattern", language)).withZone(berlinZone)
        val time = DateTimeFormatter.ofPattern(translator.raw("network.lastseen.time-pattern", language)).withZone(berlinZone)
        audience.sendTranslated(
            "network.lastseen.seen",
            "player" to name, "date" to lastSeen.format(date), "time" to lastSeen.format(time),
        )
    }

    /** Sends [message] to every player in the network, framed in each player's language. */
    fun broadcast(audience: Audience, message: Component) {
        val players = SurfCoreApi.onlinePlayers()
        players.forEach { player ->
            player.sendText(SurfTranslations.translate(player.uuid, "network.broadcast.message", "message" to message))
        }
        audience.sendTranslated("network.broadcast.sent", "count" to players.size)
    }

    // ---- teleport ------------------------------------------------------------------------------

    /**
     * Teleports [player] (who is [audience]) to [target]: on the same server with
     * [teleportLocally] (returns whether [target] was found here), otherwise by sending [player]
     * to [target]'s server, which teleports them on arrival.
     */
    suspend fun teleport(
        audience: Audience,
        player: SurfPlayer,
        target: SurfPlayer,
        teleportLocally: suspend () -> Boolean,
    ) {
        audience.sendTranslated("network.teleport.teleporting", "player" to target.nameOrUuid())
        when (val result = PlayerTeleportService.teleport(player, target, teleportLocally)) {
            SurfTeleportResult.TargetOffline -> audience.sendTranslated("network.teleport.target-no-server")
            SurfTeleportResult.TargetNotHere -> audience.sendTranslated("network.teleport.target-not-here")
            is SurfTeleportResult.TransferFailed -> audience.sendTranslated(
                "network.teleport.transfer-failed",
                "reason" to TransferMessages.failure(result.result, audience.language()),
            )
            // The sender is the player, so they are online; success is reported by whoever teleports.
            SurfTeleportResult.PlayerOffline, SurfTeleportResult.Requested, SurfTeleportResult.Teleported -> Unit
        }
    }

    /** Tells [audience] they arrived at [targetName]. */
    fun teleported(audience: Audience, targetName: String) =
        audience.sendTranslated("network.teleport.success", "player" to targetName)
}
