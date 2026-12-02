package dev.slne.surf.core.microservice.transaction.db.account

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.ReferenceOption
import dev.slne.surf.database.table.AuditableLongIdTable

object AccountMemberTable : AuditableLongIdTable("${CoreSchemas.transaction}.account_members") {
    val accountId = reference(
        "account_id",
        AccountTable,
        onDelete = ReferenceOption.CASCADE,
        onUpdate = ReferenceOption.CASCADE
    )

    val memberId = nativeUuid("member_id")

    init {
        uniqueIndex(accountId, memberId)
    }
}
