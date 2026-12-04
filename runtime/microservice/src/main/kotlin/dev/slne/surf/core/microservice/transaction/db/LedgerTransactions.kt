package dev.slne.surf.core.microservice.transaction.db

import dev.slne.surf.database.libs.io.r2dbc.spi.IsolationLevel
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.R2dbcTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction

/**
 * The isolation level of every transaction that reads or writes the ledger.
 *
 * surf-database-r2dbc defaults to `READ UNCOMMITTED`. The writer inserts a debit before it checks
 * the minimum balance and rolls back on a violation, so a weaker level would let balance queries
 * see bookings that never happen.
 */
val LEDGER_ISOLATION: IsolationLevel = IsolationLevel.READ_COMMITTED

/** [suspendTransaction] with [LEDGER_ISOLATION]. */
suspend fun <T> ledgerTransaction(
    readOnly: Boolean = false,
    statement: suspend R2dbcTransaction.() -> T
): T = suspendTransaction(transactionIsolation = LEDGER_ISOLATION, readOnly = readOnly, statement = statement)
