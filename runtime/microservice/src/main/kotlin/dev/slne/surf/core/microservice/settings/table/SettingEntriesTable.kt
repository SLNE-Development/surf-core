package dev.slne.surf.core.microservice.settings.table

import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.database.columns.nativeUuid
import dev.slne.surf.database.table.AuditableLongIdTable

object SettingEntriesTable : AuditableLongIdTable("${CoreSchemas.settings}.settings_entries") {
    val settingName = varchar("setting_name", 255).references(SettingsTable.name)
    val playerUuid = nativeUuid("player_uuid")
    val value = text("value")

    init {
        uniqueIndex(settingName, playerUuid)
        index(false, playerUuid)
    }
}
