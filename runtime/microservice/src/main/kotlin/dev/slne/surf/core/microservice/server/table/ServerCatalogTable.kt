package dev.slne.surf.core.microservice.server.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.time.offsetDateTime
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Table

/**
 * The persistent server catalog (API-03): every server and proxy that ever registered, keyed by
 * its stable name. New in 3.1, created by `SchemaUtils.create`.
 */
object ServerCatalogTable : Table("${CoreSchemas.core}.server_catalog") {
    val name = varchar("name", 255)
    val displayName = varchar("display_name", 255)
    val category = varchar("category", 255)
    val proxy = bool("proxy")
    val firstSeen = offsetDateTime("first_seen")
    val lastSeen = offsetDateTime("last_seen")

    override val primaryKey = PrimaryKey(name)
}
