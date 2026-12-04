package dev.slne.surf.core.microservice.deathmessages.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.component
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.columns.time.offsetDateTime
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.dao.id.LongIdTable

/**
 * The deaths recorded by the former surf-deathmessages plugin (same table and schema), now owned
 * by the microservice and shared by every Paper server: [server] says where a death happened
 * (`null` for deaths recorded before it was stored). The column and the indexes are added to an
 * existing table by [DeathsTableMigration].
 */
object DeathsTable : LongIdTable("${CoreSchemas.deathMessages}.death_deaths") {
    val deathId = nativeUuid("death_uuid").uniqueIndex()
    val playerId = nativeUuid("player_uuid")

    val worldId = nativeUuid("world_uuid")
    val x = double("x")
    val y = double("y")
    val z = double("z")

    val diedAt = offsetDateTime("died_at")
    val reason = component("reason").nullable()
    val isKeepInventory = bool("isKeepInventory")
    val lostItems = blob("lost_items")
    val server = varchar("server", 64).nullable()
}
