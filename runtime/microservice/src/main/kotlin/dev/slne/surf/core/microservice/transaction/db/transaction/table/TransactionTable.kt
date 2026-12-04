package dev.slne.surf.core.microservice.transaction.db.transaction.table

import dev.slne.surf.core.api.transaction.TransactionState
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.transaction.db.account.AccountTable
import dev.slne.surf.core.microservice.transaction.db.currency.CurrencyTable
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ReferenceOption
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.isNotNull
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.neq
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.or
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.javatime.timestamp
import dev.slne.surf.database.table.AuditableLongIdTable

object TransactionTable : AuditableLongIdTable("${CoreSchemas.transaction}.transactions") {
    /** The covering index of the balance sum; created by TransactionMigrations v4 only. */
    const val BALANCE_INDEX = "transactions_balance_idx"

    const val SENDER_FK = "transactions_sender_account_fkey"
    const val RECEIVER_FK = "transactions_receiver_account_fkey"
    const val CURRENCY_FK = "transactions_currency_fkey"

    val identifier = nativeUuid("identifier")
        .uniqueIndex()

    val initiator = nativeUuid("initiator_id")
        .nullable()

    // The ledger is append-only: deleting an account or currency must never take ledger rows with
    // it (both sides of a transfer would disappear and change the counter account's balance), so
    // the foreign keys restrict deletes. The constraint names are the ones TransactionMigrations
    // v2 gives existing databases.
    val sender = optReference(
        "sender_account", AccountTable,
        onUpdate = ReferenceOption.CASCADE,
        onDelete = ReferenceOption.RESTRICT,
        fkName = SENDER_FK
    ).clientDefault { null }

    val receiver = optReference(
        "receiver_account", AccountTable,
        onUpdate = ReferenceOption.CASCADE,
        onDelete = ReferenceOption.RESTRICT,
        fkName = RECEIVER_FK
    ).clientDefault { null }

    val currency = reference(
        "currency", CurrencyTable,
        onUpdate = ReferenceOption.CASCADE,
        onDelete = ReferenceOption.RESTRICT,
        fkName = CURRENCY_FK
    )

    val amount = decimal("amount", 20, 10)

    val ignoreMinimumAmount = bool("ignore_minimum_amount")
        .default(false)

    val state = enumerationByName<TransactionState>("state", 16)
        .default(TransactionState.COMMITTED)

    val expiresAt = timestamp("expires_at")
        .nullable()

    val operationId = nativeUuid("operation_id")
        .nullable()

    init {
        index(false, receiver, currency)
        index(false, state, expiresAt)
        index(false, operationId, state, expiresAt)
        check("transactions_pending_has_expiration") {
            (state neq TransactionState.PENDING) or expiresAt.isNotNull()
        }
        check("transactions_pending_has_operation") {
            (state neq TransactionState.PENDING) or operationId.isNotNull()
        }
    }
}