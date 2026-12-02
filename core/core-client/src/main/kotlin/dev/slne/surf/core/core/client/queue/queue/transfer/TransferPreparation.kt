package dev.slne.surf.core.core.client.queue.queue.transfer

import dev.slne.surf.core.api.player.SurfPlayer

/**
 * Whether a queued player can be sent to the queue's server right now.
 */
sealed interface TransferPreparation {
    class Ready(val player: SurfPlayer) : TransferPreparation
    class Rejected(val action: TransferAction) : TransferPreparation
}
