package dev.slne.surf.core.microservice.commandcontrol.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.Table
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.javatime.timestamp

/**
 * The commandcontrol groups: one row per (scope, name). `commands` is a JSON array of lowercase
 * labels, `permission` empty for "everybody". Documented for other writers in
 * `docs/commandcontrol.md`.
 */
object CommandControlGroupsTable : Table("${CoreSchemas.core}.command_control_groups") {
    val scope = varchar("scope", 160)
    val name = varchar("name", 64)
    val permission = varchar("permission", 255)
    val commands = text("commands")
    val updatedAt = timestamp("updated_at")
    val updatedBy = varchar("updated_by", 64)

    override val primaryKey = PrimaryKey(scope, name)
}
