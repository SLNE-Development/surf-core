package dev.slne.surf.core.core.client.contentcreator.client

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.contentcreator.ContentCreator
import dev.slne.surf.core.core.client.contentcreator.service.ContentCreatorService
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope

object ContentClientManager {
    private val log = logger()

    private val clients = setOf(ModernCoreTwitchClient)

    /** The clients [startAll] started; only these are asked to watch streams. */
    @Volatile
    private var started: Set<ContentClient> = emptySet()

    /**
     * Starts every configured client; an unconfigured one (no credentials) is skipped with one
     * warning instead of failing every request later.
     */
    suspend fun startAll(pluginScope: CoroutineScope) {
        val configured = clients.filter { client ->
            client.isConfigured.also { configured ->
                if (!configured) {
                    log.atWarning().log("%s is not configured and stays off.", client.javaClass.simpleName)
                }
            }
        }

        configured.forEach {
            it.build(pluginScope)
            it.registerStateChangeListener()
            it.startRefresh(pluginScope)
        }
        started = configured.toSet()
    }

    /** Restarts the periodic live state refresh of every started client (interval changed). */
    fun restartRefresh() {
        started.forEach { it.restartRefresh() }
    }

    fun closeAll() {
        started = emptySet()
        clients.forEach { client ->
            try {
                client.close()
            } catch (e: Exception) {
                log.atWarning()
                    .withCause(e)
                    .log("Failed to close content client ${client.javaClass.simpleName}.")
            }
        }
    }

    @JvmName("enableStreamEventListenerUUIDs")
    suspend fun enableStreamEventListener(uuids: ObjectSet<UUID>) {
        val contentCreators = ContentCreatorService.getContentCreators(uuids)
        enableStreamEventListener(contentCreators)
    }

    suspend fun enableStreamEventListener(uuid: UUID) {
        val contentCreator = ContentCreatorService.getContentCreator(uuid) ?: return
        enableStreamEventListener(contentCreator)
    }

    @JvmName("enableStreamEventListenerContentCreators")
    suspend fun enableStreamEventListener(contentCreators: ObjectSet<out ContentCreator>) {
        forEachClient("enable stream event listeners") { it.enableStreamEventListener(contentCreators) }
    }

    suspend fun enableStreamEventListener(contentCreator: ContentCreator) {
        forEachClient("enable stream event listener for $contentCreator") {
            it.enableStreamEventListener(contentCreator)
        }
    }

    suspend fun disableStreamEventListener(contentCreator: ContentCreator) {
        forEachClient("disable stream event listener for $contentCreator") {
            it.disableStreamEventListener(contentCreator)
        }
    }

    private suspend fun forEachClient(action: String, block: suspend (ContentClient) -> Unit) {
        for (client in started) {
            try {
                block(client)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.atWarning()
                    .withCause(e)
                    .log("Failed to $action on ${client.javaClass.simpleName}.")
            }
        }
    }
}
