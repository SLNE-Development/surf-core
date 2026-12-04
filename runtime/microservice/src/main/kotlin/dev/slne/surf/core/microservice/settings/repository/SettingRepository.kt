package dev.slne.surf.core.microservice.settings.repository

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.settings.setting.Setting
import dev.slne.surf.core.microservice.settings.table.SettingsTable
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.core.inList
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.select
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.upsert
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList

private val log = logger()

object SettingRepository {
    suspend fun loadSettings(): List<Setting> = suspendTransaction {
        SettingsTable.select(SettingsTable.name, SettingsTable.defaultValue).map {
            Setting(
                name = it[SettingsTable.name],
                defaultValue = it[SettingsTable.defaultValue]
            )
        }.toList()
    }

    /**
     * Stores every setting of [defaultValues], replacing the default value of existing ones; a
     * changed default is logged, because two servers declaring different defaults for the same
     * setting would otherwise overwrite each other unnoticed.
     */
    suspend fun createSettings(defaultValues: Map<String, String>): List<Setting> = suspendTransaction {
        val existing = SettingsTable
            .select(SettingsTable.name, SettingsTable.defaultValue)
            .where(SettingsTable.name inList defaultValues.keys)
            .map { it[SettingsTable.name] to it[SettingsTable.defaultValue] }
            .toList()
            .toMap()

        defaultValues.map { (name, defaultValue) ->
            val previous = existing[name]
            if (previous != null && previous != defaultValue) {
                log.atInfo().log("Default value of setting %s changed from '%s' to '%s'", name, previous, defaultValue)
            }

            SettingsTable.upsert(SettingsTable.name) {
                it[SettingsTable.name] = name
                it[SettingsTable.defaultValue] = defaultValue
            }

            Setting(name, defaultValue)
        }
    }
}
