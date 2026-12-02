package dev.slne.surf.core.paper.transaction

import dev.slne.surf.api.paper.hook.papi.SurfPaperPAPIHook
import dev.slne.surf.core.core.client.transaction.TransactionClient
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.transaction.command.registerTransactionCommands
import dev.slne.surf.core.paper.transaction.command.transactionAdminActions
import dev.slne.surf.core.paper.transaction.papi.TransactionPapiExpansion

/**
 * The transaction feature (formerly the `surf-transaction-paper` plugin): currencies, balances,
 * `/balance`, `/pay`, `/surfcore transaction …` and the PlaceholderAPI expansion
 * `surf-transaction`.
 */
object PaperTransactionFeature : PaperFeature {
    override val name = TransactionClient.FEATURE

    override suspend fun onLoad() {
        TransactionClient.load()
    }

    override suspend fun onEnable() {
        TransactionClient.enable()
        registerTransactionCommands()
        SurfPaperPAPIHook.register(TransactionPapiExpansion)
    }

    override suspend fun onDisable() {
        TransactionClient.disable()
    }

    override fun adminActions() = transactionAdminActions()
}
