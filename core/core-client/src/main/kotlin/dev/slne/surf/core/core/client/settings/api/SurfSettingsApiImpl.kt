package dev.slne.surf.core.core.client.settings.api

import com.google.auto.service.AutoService
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.core.client.settings.PlayerSetting
import dev.slne.surf.core.api.settings.setting.Setting
import dev.slne.surf.core.api.settings.setting.SettingKey
import dev.slne.surf.core.core.client.settings.platform.SettingsPlatform
import dev.slne.surf.core.core.client.settings.service.SettingsService
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*
import net.kyori.adventure.util.Services

private val log = logger()

@AutoService(SurfSettingsApi::class)
class SurfSettingsApiImpl : SurfSettingsApi, Services.Fallback {
    /**
     * The value [playerUuid] saved, otherwise [SettingKey.defaultValue]: the key's default is the
     * typed truth of the code asking, also when the database still has an older default.
     */
    override fun <T : Any> getSettingValue(playerUuid: UUID, key: SettingKey<T>): T =
        decode(key, SettingsService.getSettingForPlayer(playerUuid, key.name)?.settingValue)

    /**
     * Players whose settings are cached here (online on this server) are answered from the cache.
     * Everyone else is loaded from the microservice without caching, so the value is never stale:
     * a player on another server may change it there at any time.
     */
    override suspend fun <T : Any> getCachedValueOrLoad(playerUuid: UUID, key: SettingKey<T>): T {
        if (SettingsService.isCached(playerUuid)) {
            return getSettingValue(playerUuid, key)
        }

        return decode(key, SettingsService.loadSettingValue(playerUuid, key.name))
    }

    /**
     * Stores [value]; registers the setting first if it is not known on this server yet (with
     * [SettingKey.defaultValue]), so the value is never dropped.
     */
    override suspend fun <T : Any> saveSetting(playerUuid: UUID, key: SettingKey<T>, value: T) {
        val setting = SettingsService.getSettingByName(key.name) ?: createSetting(key)

        SettingsService.savePlayerSetting(
            playerUuid,
            PlayerSetting(setting = setting, settingValue = key.serialize(value))
        )
    }

    override suspend fun <T : Any> createSetting(key: SettingKey<T>): Setting =
        SettingsService.createSetting(key.name, key.serialize(key.defaultValue))

    override fun <T : Any> getSetting(key: SettingKey<T>): Setting? =
        SettingsService.getSettingByName(key.name)

    override fun getSettings(): ObjectSet<Setting> = SettingsService.settings

    override fun openSettingsGui(playerUuid: UUID) {
        SettingsPlatform.openSettingsGui(playerUuid)
    }

    /**
     * [value] read with [key], or [SettingKey.defaultValue] if there is none or it cannot be read
     * (for example a value stored by an older version with another type), so a bad stored value
     * never makes the caller fail.
     */
    internal fun <T : Any> decode(key: SettingKey<T>, value: String?): T {
        value ?: return key.defaultValue

        return try {
            key.deserialize(value)
        } catch (e: RuntimeException) {
            log.atWarning().log(
                "Stored value '%s' of setting %s cannot be read, using its default: %s", value, key.name, e.toString()
            )
            key.defaultValue
        }
    }
}
