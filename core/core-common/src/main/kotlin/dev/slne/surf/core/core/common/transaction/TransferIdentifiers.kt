package dev.slne.surf.core.core.common.transaction

import java.util.*

/**
 * The identifiers of the two sides of a transfer. The caller picks the sender side's (the
 * idempotency key of the whole transfer); the receiver side's is derived from it, so repeating a
 * transfer with the same identifier produces the same pair and the microservice recognizes the
 * repetition.
 */
object TransferIdentifiers {

    /** The identifier of the receiver side of the transfer whose sender side is [senderIdentifier]. */
    fun receiverSide(senderIdentifier: UUID): UUID =
        UUID.nameUUIDFromBytes("surf-core:transfer-receiver:$senderIdentifier".toByteArray(Charsets.UTF_8))
}
