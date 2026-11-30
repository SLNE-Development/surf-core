package dev.slne.surf.core.velocity.join

import com.github.shynixn.mccoroutine.velocity.registerSuspend
import com.velocitypowered.api.event.ResultedEvent
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.connection.LoginEvent
import com.velocitypowered.api.event.player.ServerPreConnectEvent
import com.velocitypowered.api.proxy.Player
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinDenial
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.core.client.join.ProxyJoinChecks
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.VelocityFeature
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import dev.slne.surf.core.velocity.plugin

/**
 * The join gates on the proxy ([JoinRequirements]).
 *
 * - Network login: the proxy's own requirements with no target server (e.g. global maintenance).
 * - Every server connection (initial server and switches): the proxy's requirements for the target
 *   (e.g. server maintenance), then the target backend's requirements (whitelist, discord-link,
 *   restart, max-players, …), asked over Redis. A refused switch keeps the player where they are and
 *   shows them the reason; a refused initial server disconnects them with it.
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
        log.atInfo().log("%s may not join the network (%s)", event.player.username, denial.requirementId)
        event.result = ResultedEvent.ComponentResult.denied(denial.reason)
    }

    @Subscribe
    suspend fun onServerPreConnect(event: ServerPreConnectEvent) {
        val target = event.result.server.orElse(null) ?: return
        val player = event.player
        val serverName = target.serverInfo.name

        val denial = checkServer(player, serverName) ?: return
        log.atInfo().log("%s may not join %s (%s)", player.username, serverName, denial.requirementId)

        event.result = ServerPreConnectEvent.ServerResult.denied()
        if (player.currentServer.isEmpty) {
            player.disconnect(denial.reason)
        } else {
            player.sendMessage(denial.reason)
        }
    }

    /** The proxy's requirements for [server], then those of the backend itself. */
    private suspend fun checkServer(player: Player, server: String): JoinDenial? {
        JoinRequirements.check(VelocityJoinAttempt(player, server))?.let { return it }

        // Only surf-core backends answer the check; asking any other server would only time out.
        if (SurfCoreApi.getServerByName(server)?.isBackend() != true) {
            return null
        }

        return ProxyJoinChecks.askBackend(player.uniqueId, player.username, server)
    }

    override fun adminActions() = listOf(
        VelocityAdminAction(
            "requirements",
            CorePermissions.Join.ADMIN_REQUIREMENTS,
            "Zeigt die Beitrittsbedingungen des Proxys",
        ) {
            anyExecutor { sender, _ ->
                val ids = JoinRequirements.ids
                sender.sendText {
                    appendInfoPrefix()
                    if (ids.isEmpty()) {
                        info("Der Proxy hat keine eigenen Beitrittsbedingungen.")
                    } else {
                        info("Beitrittsbedingungen des Proxys (in Prüfreihenfolge): ")
                        variableValue(ids.joinToString(", "))
                    }
                    info(" Backends prüfen zusätzlich ihre eigenen.")
                }
            }
        },
    )
}

private class VelocityJoinAttempt(private val player: Player, override val server: String?) : JoinAttempt {
    override val uuid get() = player.uniqueId
    override val name: String get() = player.username
    override suspend fun hasPermission(permission: String) = player.hasPermission(permission)
}
