package dev.slne.surf.core.microservice.settings.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.table.AuditableLongIdTable

object SettingsTable : AuditableLongIdTable("${CoreSchemas.settings}.settings_settings") {
    val name = varchar("name", 255).uniqueIndex()
    val defaultValue = text("default_value")
}
