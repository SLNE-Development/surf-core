package dev.slne.surf.core.api.transaction

import dev.slne.surf.core.api.transaction.user.TransactionUser
import java.util.*

/**
 * The transaction feature seen from one player: their [TransactionUser] (balances, deposits,
 * withdrawals, transfers and accounts).
 *
 * ```kotlin
 * val balance = surfPlayer.transactionUser.balance(Currency.default())
 * ```
 */
interface TransactionCapability {
    val uuid: UUID

    /** The transaction user of this player; creating it is free and does not touch the network. */
    val transactionUser: TransactionUser
        get() = TransactionUser.byUuid(uuid)
}
