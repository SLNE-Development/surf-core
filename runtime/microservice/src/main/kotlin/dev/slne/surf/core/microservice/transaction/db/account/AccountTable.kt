package dev.slne.surf.core.microservice.transaction.db.account

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.table.AuditableLongIdTable

object AccountTable : AuditableLongIdTable("${CoreSchemas.transaction}.accounts") {
    /** The unique index on [accountId]; TransactionMigrations v3 adds it to existing databases. */
    const val ACCOUNT_ID_INDEX = "accounts_account_id_key"

    val accountId = nativeUuid("account_id").uniqueIndex(ACCOUNT_ID_INDEX)
    val ownerId = nativeUuid("owner_id")
    val name = varchar("name", 64).uniqueIndex()
    val defaultAccount = bool("default_account").default(false)
}
