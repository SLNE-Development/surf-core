package dev.slne.surf.core.api.settings

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.settings.setting.Setting
import dev.slne.surf.core.api.settings.setting.SettingKey
import it.unimi.dsi.fastutil.objects.ObjectSet
import java.util.*

private val instance = requiredFeatureService<SurfSettingsApi>("settings")

public interface SurfSettingsApi {
    /**
     * Gets the value of a setting for a player using a typesafe [SettingKey].
     * Returns the [SettingKey.defaultValue] if the player has no value set.
     */
    public fun <T : Any> getSettingValue(playerUuid: UUID, key: SettingKey<T>): T

    /**
     * Gets the value of a setting for an offline player using a typesafe [SettingKey].
     * Returns the cached value, or loaded from the database or the [SettingKey.defaultValue] if the player has no value set.
     */
    public suspend fun <T : Any> getCachedValueOrLoad(playerUuid: UUID, key: SettingKey<T>): T

    /**
     * Saves a typesafe setting value for a player.
     */
    public suspend fun <T : Any> saveSetting(playerUuid: UUID, key: SettingKey<T>, value: T)

    /**
     * Creates a setting from a typesafe [SettingKey], using its default value.
     */
    public suspend fun <T : Any> createSetting(key: SettingKey<T>): Setting

    /**
     * Gets the [Setting] definition for a typesafe [SettingKey].
     */
    public fun <T : Any> getSetting(key: SettingKey<T>): Setting?

    /**
     * Gets all registered settings.
     */
    public fun getSettings(): ObjectSet<Setting>

    /**
     * Opens the settings GUI for a player.
     */
    public fun openSettingsGui(playerUuid: UUID)

    public companion object : SurfSettingsApi by instance {
        public val INSTANCE: SurfSettingsApi get() = instance
    }
}
