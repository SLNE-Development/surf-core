package dev.slne.surf.core.minestom.transaction

import dev.slne.surf.core.core.client.transaction.TransactionClient
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.transaction.command.registerTransactionCommands
import dev.slne.surf.core.minestom.transaction.command.transactionAdminActions

/**
 * The transaction feature (formerly the `surf-transaction-minestom` plugin): currencies,
 * balances, `/balance`, `/pay` and `/surfcore transaction …`.
 */
object TransactionMinestomFeature : MinestomFeature {
    override val id = TransactionClient.FEATURE

    override suspend fun onLoad() {
        TransactionClient.load()
    }

    override suspend fun onEnable() {
        TransactionClient.enable()
        registerTransactionCommands()
    }

    override suspend fun onDisable() {
        TransactionClient.disable()
    }

    override fun adminActions() = transactionAdminActions()
}
