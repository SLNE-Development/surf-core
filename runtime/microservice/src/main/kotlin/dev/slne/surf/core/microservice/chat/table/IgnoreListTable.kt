package dev.slne.surf.core.microservice.chat.table

import dev.slne.surf.core.microservice.PlayerSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.table.AuditableLongIdTable

object IgnoreListTable : AuditableLongIdTable("${PlayerSchemas.chat}.chat_ignorelist_entries") {
    val userUuid = nativeUuid("user_id").index()
    val ignoredUuid = nativeUuid("target_uuid")

    init {
        uniqueIndex(userUuid, ignoredUuid)
    }
}