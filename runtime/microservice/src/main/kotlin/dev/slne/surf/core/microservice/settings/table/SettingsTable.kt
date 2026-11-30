package dev.slne.surf.core.microservice.settings.table

import dev.slne.surf.core.microservice.PlayerSchemas
import dev.slne.surf.database.table.AuditableLongIdTable

object SettingsTable : AuditableLongIdTable("${PlayerSchemas.settings}.settings_settings") {
    val name = varchar("name", 255).uniqueIndex()
    val defaultValue = text("default_value")
}
