package dev.slne.surf.core.core.common.settings.rpc

import dev.slne.surf.core.api.settings.setting.Setting
import dev.slne.surf.rabbitmq.api.rpc.RpcService
import java.util.*

/**
 * The registered settings and the values players chose for them, stored by the microservice.
 */
@RpcService
interface SettingsRpcService {
    /** Every registered setting. */
    suspend fun findAllSettings(): List<Setting>

    /**
     * Registers every setting of [defaultValues] (setting name to default value) in one
     * transaction, replacing the default value of settings that already exist (logged when it
     * changes). Clients send the settings they declare whose default is new to them.
     */
    suspend fun createSettings(defaultValues: Map<String, String>): List<Setting>

    /**
     * The values [playerUuid] saved, by setting name, also those equal to the default. Settings
     * without a saved value are missing.
     */
    suspend fun findPlayerSettings(playerUuid: UUID): Map<String, String>

    /** Stores [value] as the value [playerUuid] chose for the setting [settingName]. */
    suspend fun savePlayerSetting(playerUuid: UUID, settingName: String, value: String)

    /**
     * Stores several values of [playerUuid] (setting name to value) in one transaction: all of
     * them or none.
     */
    suspend fun savePlayerSettings(playerUuid: UUID, values: Map<String, String>)
}
