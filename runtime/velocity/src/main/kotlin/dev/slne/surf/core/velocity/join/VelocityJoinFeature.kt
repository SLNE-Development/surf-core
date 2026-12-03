package dev.slne.surf.core.velocity.join

import com.github.shynixn.mccoroutine.velocity.registerSuspend
import dev.slne.surf.monitoring.metrics.SurfMetrics
import com.velocitypowered.api.event.ResultedEvent
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.connection.LoginEvent
import com.velocitypowered.api.event.player.ServerPreConnectEvent
import com.velocitypowered.api.proxy.Player
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.join.JoinDenial
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.join.LocalizedJoinAttempt
import dev.slne.surf.core.core.client.join.ProxyJoinChecks
import dev.slne.surf.core.core.client.join.joinRequirementsMessage
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.core.velocity.transfer.ServerConnectDenials

/**
 * The join gates on the proxy ([JoinRequirements]).
 *
 * - Network login: the proxy's own requirements with no target server (e.g. global maintenance).
 * - Every server connection (initial server and switches): the proxy's requirements for the target
 *   (e.g. server maintenance), then the target backend's requirements (whitelist, discord-link,
 *   restart, max-players, …), asked over Redis. A refused switch keeps the player where they are and
 *   shows them the reason; a refused initial server disconnects them with it. A switch requested by
 *   surf-core ([ServerConnectDenials]) answers the refusal to the requester; a quiet requester (the
 *   queue) tells the player itself.
 *
 * Refusals are written in the player's language; the backend gets it with the check, since it does
 * not know the player yet.
 */
object VelocityJoinFeature : VelocityFeature {
    override val id = "join"

    private val log = logger()

    override suspend fun onEnable() {
        plugin.eventManager.registerSuspend(plugin, this)
    }

    @Subscribe
    suspend fun onLogin(event: LoginEvent) {
        if (!event.result.isAllowed) {
            return
        }

        val denial = JoinRequirements.check(VelocityJoinAttempt(event.player, null)) ?: return
        SurfMetrics.joinDenied(denial.requirementId)
        log.atInfo().log("%s may not join the network (%s)", event.player.username, denial.requirementId)
        event.result = ResultedEvent.ComponentResult.denied(denial.reason)
    }

    @Subscribe
    suspend fun onServerPreConnect(event: ServerPreConnectEvent) {
        val target = event.result.server.orElse(null) ?: return
        val player = event.player
        val serverName = target.serverInfo.name

        val denial = checkServer(player, serverName) ?: return
        SurfMetrics.joinDenied(denial.requirementId)
        log.atInfo().log("%s may not join %s (%s)", player.username, serverName, denial.requirementId)

        event.result = ServerPreConnectEvent.ServerResult.denied()
        // A request of surf-core (e.g. the queue) gets the refusal as its result.
        val requesterReports = ServerConnectDenials.recordDenial(player.uniqueId, serverName, denial)
        if (player.currentServer.isEmpty) {
            player.disconnect(denial.reason)
        } else if (!requesterReports) {
            player.sendMessage(denial.reason)
        }
    }

    /** The proxy's requirements for [server], then those of the backend itself. */
    private suspend fun checkServer(player: Player, server: String): JoinDenial? {
        val attempt = VelocityJoinAttempt(player, server)
        JoinRequirements.check(attempt)?.let { return it }

        // Only surf-core backends answer the check; asking any other server would only time out.
        if (SurfCoreApi.getServerByName(server)?.isBackend() != true) {
            return null
        }

        return ProxyJoinChecks.askBackend(player.uniqueId, player.username, server, attempt.language)
    }

    override fun adminActions() = listOf(
        VelocityAdminAction(
            "requirements",
            CorePermissions.Join.ADMIN_REQUIREMENTS,
            "join.admin.help.requirements-proxy",
        ) {
            anyExecutor { sender, _ ->
                sender.sendMessage(joinRequirementsMessage(sender.language(), JoinRequirements.ids, proxy = true))
            }
        },
    )
}

private class VelocityJoinAttempt(private val player: Player, override val server: String?) : LocalizedJoinAttempt {
    override val uuid get() = player.uniqueId
    override val name: String get() = player.username
    override suspend fun hasPermission(permission: String) = player.hasPermission(permission)

    /**
     * Once the player is registered on the proxy (server connections) the full lookup (setting, then
     * client); during the login only the client's locale, if it reported one yet.
     */
    override val language: String
        get() = if (plugin.proxy.getPlayer(player.uniqueId).isPresent) {
            SurfTranslations.language(player.uniqueId)
        } else {
            Languages.ofLocale(player.effectiveLocale)
        }
}
