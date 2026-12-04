package dev.slne.surf.core.core.client.queue.queue.transfer

/**
 * Whether a queued player can be sent to the queue's server right now.
 */
sealed interface TransferPreparation {
    data object Ready : TransferPreparation
    class Rejected(val action: TransferAction) : TransferPreparation
}
