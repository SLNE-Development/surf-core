package dev.slne.surf.core.velocity.server

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.event.Continuation
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyPreShutdownEvent
import com.velocitypowered.api.proxy.Player
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.state.SurfServerState
import dev.slne.surf.core.core.common.transfer.SurfProxyServerConnectionResult
import dev.slne.surf.core.api.velocity.util.surfPlayer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.player.ConnectionMessages
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.server.SurfServerService

import dev.slne.surf.core.velocity.plugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.core.common.transfer.PlayerTransferService

@Suppress("UnstableApiUsage")
object VelocityServerListener {

    @Subscribe(priority = Short.MIN_VALUE)
    fun onPreShutdown(event: ProxyPreShutdownEvent, continuation: Continuation) {
        val currentProxy = SurfCoreApi.currentProxy()

        // First, so no other proxy picks this one as a target any more.
        runCatching { SurfServerService.updateOwn { it.withState(SurfServerState.STOPPING) } }
            .onFailure { plugin.logger.warn("Failed to mark this proxy as stopping", it) }

        // Only this proxy's players are affected.
        plugin.proxy.allPlayers.forEach {
            it.sendMessage(SurfTranslations.translate(it.uniqueId, "core.proxy.restart-notice"))
        }

        val proxyCounts = PlayerSessionService.countsByProxy()
        val targets = SurfServerService.proxyServers
            .filter { it.name != currentProxy.name && it.state == SurfServerState.RUNNING }
            .map { ProxyDistribution.Target(it.name, it.maxPlayers - proxyCounts.getInt(it.name)) }
        val proxiesByName = SurfServerService.proxyServers.associateBy { it.name }

        val successCount = AtomicInteger(0)
        val failureMap =
            ConcurrentHashMap<SurfProxyServerConnectionResult.Status, MutableSet<String>>()

        fun recordFailure(status: SurfProxyServerConnectionResult.Status, player: Player) {
            failureMap.computeIfAbsent(status) { ConcurrentHashMap.newKeySet() }.add(player.username)
        }

        plugin.container.launch {
            try {
                plugin.logger.info("Proxy shutting down, moving players to other proxies...")

                supervisorScope {
                    val assignment = ProxyDistribution.assign(plugin.proxy.allPlayers.toList(), targets)

                    val jobs = assignment.map { (player, targetName) ->
                        async {
                            val target = targetName?.let(proxiesByName::get)
                            if (target == null) {
                                recordFailure(SurfProxyServerConnectionResult.Status.SERVER_NOT_FOUND, player)
                                player.disconnect(buildDisconnectComponent(player.uniqueId))
                                return@async
                            }

                            try {
                                val result = PlayerTransferService.send(player.uniqueId, target)

                                if (result.status == SurfProxyServerConnectionResult.Status.SUCCESS) {
                                    successCount.incrementAndGet()
                                } else {
                                    recordFailure(result.status, player)
                                    player.disconnect(buildDisconnectComponent(player.uniqueId))
                                }
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                recordFailure(SurfProxyServerConnectionResult.Status.ERR_UNKNOWN, player)
                                plugin.logger.error(
                                    "Failed to move player ${player.username} during shutdown!",
                                    e
                                )
                            }
                        }
                    }

                    plugin.logger.info("Redirecting ${jobs.size} players to other proxies...")
                    jobs.awaitAll()
                }

                val totalFailures = failureMap.values.sumOf { it.size }
                val totalPlayers = successCount.get() + totalFailures

                plugin.logger.info("*" + "-".repeat(20) + "Shutdown Report " + "-".repeat(20) + "*")
                plugin.logger.info("Total players processed: $totalPlayers")
                plugin.logger.info("Successfully redirected: ${successCount.get()}")
                plugin.logger.info("Failed: $totalFailures")

                failureMap.forEach { (status, players) ->
                    plugin.logger.warn(
                        "Status: $status | Count: ${players.size} | Players: ${
                            players.joinToString(", ")
                        }"
                    )
                }

                plugin.logger.info("*" + "-".repeat(20) + "End Shutdown Report " + "-".repeat(20) + "*")
                plugin.logger.info("All redirect attempts completed. Proxy can safely shut down now.")

            } catch (e: Exception) {
                plugin.logger.error(
                    "Unexpected error during proxy shutdown handling!",
                    e
                )
            } finally {
                continuation.resume()
            }
        }
    }

    private fun buildDisconnectComponent(uuid: UUID) = ConnectionMessages.disconnect(
        SurfTranslations.language(uuid),
        "core.proxy.shutdown-title",
        "core.proxy.no-other-proxy",
        discordLink = true,
    )
}
