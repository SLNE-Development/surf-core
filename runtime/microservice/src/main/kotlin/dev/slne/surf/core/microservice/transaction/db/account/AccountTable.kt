package dev.slne.surf.core.microservice.transaction.db.account

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.table.AuditableLongIdTable

object AccountTable : AuditableLongIdTable("${CoreSchemas.transaction}.accounts") {
    val accountId = nativeUuid("account_id").index()
    val ownerId = nativeUuid("owner_id")
    val name = varchar("name", 64).uniqueIndex()
    val defaultAccount = bool("default_account").default(false)
}
