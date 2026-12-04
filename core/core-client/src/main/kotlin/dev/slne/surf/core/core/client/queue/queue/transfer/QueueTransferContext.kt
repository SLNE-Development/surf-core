package dev.slne.surf.core.core.client.queue.queue.transfer

import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.api.queue.SurfQueueApi
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.queue.config.SurfQueueConfig
import dev.slne.surf.core.core.common.queue.QueueSystem
import dev.slne.surf.core.core.common.queue.queue.RedisQueueLockManager
import java.util.*
import net.kyori.adventure.text.Component
import dev.slne.surf.core.api.SurfCoreApi

/**
 * Everything [QueueTransferProcessor] needs besides its store: the target server, the network and
 * the clock. [Default] is the real network; tests replace it.
 */
interface QueueTransferContext {
    /** Whether the queue's server accepts players at all (it is this server and it finished loading). */
    val isLoaded: Boolean

    /** Free places on the target server, `null` if the server is not registered. */
    suspend fun availableSlots(): Int?

    /** At most this many transfers start per tick. */
    val maxTransfersPerTick: Int

    fun now(): Long

    /** Runs [block] holding the queue's transfer lock (`acquired` is `false` if another node holds it). */
    suspend fun <T> withTransferLock(block: suspend (acquired: Boolean) -> T): T

    fun prepare(uuid: UUID): TransferPreparation

    /** Sends [uuid] to the target server; the action and the reason the server or a join gate gave. */
    suspend fun connect(uuid: UUID): Pair<TransferAction, Component?>

    /** Sends [uuid] the translation [key] in their language. */
    fun notify(uuid: UUID, key: String, vararg placeholders: Pair<String, Any?>)

    class Default(
        private val serverName: String,
        private val lockManager: RedisQueueLockManager,
    ) : QueueTransferContext {
        private val transfer = QueueTransfer(serverName)

        override val isLoaded get() = QueueSystem.isLoaded

        override suspend fun availableSlots(): Int? {
            val server = SurfCoreApi.server(serverName) ?: return null
            return SurfQueueApi.availableSlotsProvider.getAvailableSlots(server)
        }

        override val maxTransfersPerTick get() = SurfQueueConfig.getConfig().maxTransfersPerSecond

        override fun now() = System.currentTimeMillis()

        override suspend fun <T> withTransferLock(block: suspend (acquired: Boolean) -> T): T =
            lockManager.withTransferLock(block)

        override fun prepare(uuid: UUID) = transfer.prepare(uuid)

        override suspend fun connect(uuid: UUID): Pair<TransferAction, Component?> {
            val server = SurfCoreApi.server(serverName) ?: return TransferAction.SERVER_NOT_FOUND to null
            return transfer.connect(uuid, server)
        }

        override fun notify(uuid: UUID, key: String, vararg placeholders: Pair<String, Any?>) {
            SurfPlayer(uuid).sendText(SurfTranslations.translate(uuid, key, *placeholders))
        }
    }
}
