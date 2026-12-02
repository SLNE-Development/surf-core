package dev.slne.surf.core.velocity.transaction

import dev.slne.surf.core.core.client.transaction.TransactionClient
import dev.slne.surf.core.velocity.VelocityFeature

/**
 * The transaction feature on the proxy (formerly the `surf-transaction-velocity` plugin). It has
 * no commands: it loads the currencies, keeps the balance cache current and delivers payment
 * notifications to the players on this proxy.
 */
object TransactionVelocityFeature : VelocityFeature {
    override val id = TransactionClient.FEATURE

    override suspend fun onLoad() {
        TransactionClient.load()
    }

    override suspend fun onEnable() {
        TransactionClient.enable()
    }

    override suspend fun onDisable() {
        TransactionClient.disable()
    }
}
