package dev.slne.surf.core.microservice.friends.db.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.columns.time.offsetDateTime
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.dao.id.LongIdTable

object FriendRequestsTable : LongIdTable("${CoreSchemas.friends}.friend_requests") {
    val senderUuid = nativeUuid("sender_uuid")
    val targetUuid = nativeUuid("target_uuid")
    val createdAt = offsetDateTime("created_at")

    init {
        uniqueIndex(senderUuid, targetUuid)
    }
}