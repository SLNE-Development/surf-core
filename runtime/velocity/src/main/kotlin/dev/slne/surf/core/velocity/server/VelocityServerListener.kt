package dev.slne.surf.core.velocity.server

import com.github.shynixn.mccoroutine.velocity.launch
import com.velocitypowered.api.event.Continuation
import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.proxy.ProxyPreShutdownEvent
import dev.slne.surf.api.core.util.mutableObjectSetOf
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.connection.SurfProxyServerConnectionResult
import dev.slne.surf.core.api.velocity.util.surfPlayer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.player.ConnectionMessages
import dev.slne.surf.core.core.common.player.PlayerSessionService
import dev.slne.surf.core.core.common.server.SurfServerService
import dev.slne.surf.core.velocity.plugin
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.supervisorScope

@Suppress("UnstableApiUsage")
object VelocityServerListener {

    @Subscribe(priority = Short.MIN_VALUE)
    fun onPreShutdown(event: ProxyPreShutdownEvent, continuation: Continuation) {
        val currentProxy = SurfProxyServer.current()

        SurfCoreApi.onlinePlayers().forEach {
            it.sendText(SurfTranslations.translate(it.uuid, "core.proxy.restart-notice"))
        }

        val initialProxyCounts = PlayerSessionService.countsByProxy()
        val targetProxies = SurfServerService.proxyServers
            .filter { it.name != currentProxy.name }
            .sortedBy { initialProxyCounts.getInt(it.name) }

        val successCount = AtomicInteger(0)
        val failureMap =
            ConcurrentHashMap<SurfProxyServerConnectionResult.Status, ObjectSet<String>>()

        plugin.container.launch {
            try {
                plugin.logger.info("Proxy shutting down, moving players to other proxies...")

                supervisorScope {
                    val players = plugin.proxy.allPlayers

                    val jobs = players.map { player ->
                        async {
                            val proxyCounts = PlayerSessionService.countsByProxy()
                            val target = targetProxies.firstOrNull {
                                proxyCounts.getInt(it.name) < it.maxPlayers
                            }

                            if (target == null) {
                                failureMap.computeIfAbsent(
                                    SurfProxyServerConnectionResult.Status.SERVER_NOT_FOUND
                                ) {
                                    mutableObjectSetOf()
                                }.add(player.username)

                                player.disconnect(buildDisconnectComponent(player.uniqueId))
                                return@async
                            }

                            try {
                                val result = player.surfPlayer.send(target)

                                if (result.status == SurfProxyServerConnectionResult.Status.SUCCESS) {
                                    successCount.incrementAndGet()
                                } else {
                                    failureMap.computeIfAbsent(result.status) {
                                        mutableObjectSetOf()
                                    }.add(player.username)

                                    player.disconnect(buildDisconnectComponent(player.uniqueId))
                                }
                            } catch (e: Exception) {
                                failureMap.computeIfAbsent(
                                    SurfProxyServerConnectionResult.Status.ERR_UNKNOWN
                                ) {
                                    mutableObjectSetOf()
                                }.add(player.username)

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
