package dev.slne.surf.core.velocity.queue.listener

import com.velocitypowered.api.event.Subscribe
import com.velocitypowered.api.event.connection.DisconnectEvent
import com.velocitypowered.api.event.connection.PostLoginEvent
import com.velocitypowered.api.event.player.ServerPostConnectEvent
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.queue.SurfQueueApi
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.SettingKeys
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.queue.queue.RedisQueueService
import dev.slne.surf.core.velocity.plugin
import dev.slne.surf.core.velocity.queue.config.VelocityQueueConfig
import dev.slne.surf.core.velocity.queue.queue.VelocityQueueImpl
import dev.slne.surf.core.velocity.queue.reconnect.QueueReconnectStore
import kotlin.jvm.optionals.getOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

object QueuePlayerListener {
    private val log = logger()

    @Subscribe
    suspend fun onPostLogin(event: PostLoginEvent) {
        val uuid = event.player.uniqueId
        coroutineScope {
            for (queue in RedisQueueService.getAll()) {
                require(queue is VelocityQueueImpl) { "Queue must be VelocityQueueImpl" }
                launch {
                    try {
                        queue.markPlayerReconnected(uuid)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        log.atWarning()
                            .withCause(e)
                            .log("Failed to clear grace period for %s in queue %s", uuid, queue.serverName)
                    }
                }
            }
        }
    }

    @Subscribe
    suspend fun onServerPostConnect(event: ServerPostConnectEvent) {
        if (event.previousServer != null) {
            return
        }

        val uuid = event.player.uniqueId

        val targetServer = try {
            QueueReconnectStore.peek(uuid)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.atWarning()
                .withCause(e)
                .log("Failed to read reconnect entry for %s", uuid)
            return
        } ?: return

        val reconnectConfig = VelocityQueueConfig.getConfig().reconnect

        if (!reconnectConfig.isEnabledFor(targetServer)) {
            QueueReconnectStore.remove(uuid)
            return
        }

        if (event.player.currentServer.getOrNull()?.serverInfo?.name == targetServer) {
            QueueReconnectStore.remove(uuid)
            return
        }

        if (plugin.proxy.getServer(targetServer).isEmpty) {
            QueueReconnectStore.remove(uuid)

            log.atWarning()
                .log(
                    "Discarded reconnect entry for %s because server %s is not registered",
                    uuid,
                    targetServer,
                )

            return
        }

        val autoQueueEnabled = try {
            SurfSettingsApi.getCachedValueOrLoad(uuid, SettingKeys.AUTO_QUEUE_AFTER_RECONNECT)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            QueueReconnectStore.remove(uuid)

            log.atWarning()
                .withCause(e)
                .log(
                    "Failed to load reconnect setting for %s",
                    uuid,
                )

            return
        }

        if (!autoQueueEnabled) {
            QueueReconnectStore.remove(uuid)
            return
        }

        try {
            val enqueued = SurfQueueApi
                .queue(targetServer)
                .enqueue(uuid)

            QueueReconnectStore.remove(uuid)

            if (enqueued) {
                // Only once it is true.
                event.player.sendTranslated("queue.reconnect.auto-queued", "server" to targetServer)
                log.atInfo()
                    .log(
                        "Automatically queued %s for %s after reconnect",
                        uuid,
                        targetServer,
                    )
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.atWarning()
                .withCause(e)
                .log(
                    "Failed to automatically queue %s for %s after reconnect",
                    uuid,
                    targetServer,
                )
        }
    }

    @Subscribe
    suspend fun onDisconnect(event: DisconnectEvent) {
        val uuid = event.player.uniqueId

        storeReconnectEntry(event)

        // A failed login (e.g. a second login of a player who is online through another proxy) is
        // no disconnect of the queued player.
        if (event.loginStatus != DisconnectEvent.LoginStatus.SUCCESSFUL_LOGIN) {
            return
        }

        coroutineScope {
            for (queue in RedisQueueService.getAll()) {
                require(queue is VelocityQueueImpl)
                launch {
                    try {
                        queue.markPlayerDisconnected(uuid)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        log.atWarning()
                            .withCause(e)
                            .log("Failed to mark disconnect for %s in queue %s", uuid, queue.serverName)
                    }
                }
            }
        }
    }

    private suspend fun storeReconnectEntry(event: DisconnectEvent) {
        if (event.loginStatus != DisconnectEvent.LoginStatus.SUCCESSFUL_LOGIN) {
            return
        }

        val reconnectConfig = VelocityQueueConfig.getConfig().reconnect

        if (!reconnectConfig.enabled) {
            return
        }

        val serverName = event.player.currentServer
            .getOrNull()
            ?.serverInfo
            ?.name
            ?: return

        if (!reconnectConfig.isEnabledFor(serverName)) {
            return
        }

        try {
            val timeoutSeconds = reconnectConfig.timeoutDuration().inWholeSeconds

            QueueReconnectStore.put(
                uuid = event.player.uniqueId,
                serverName = serverName,
                timeoutSeconds = timeoutSeconds,
            )

            log.atInfo()
                .log(
                    "Stored reconnect entry for %s to %s for %d seconds",
                    event.player.uniqueId,
                    serverName,
                    timeoutSeconds,
                )
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            log.atWarning()
                .withCause(e)
                .log(
                    "Failed to store reconnect entry for %s to %s",
                    event.player.uniqueId,
                    serverName,
                )
        }
    }
}