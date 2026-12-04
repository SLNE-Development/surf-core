package dev.slne.surf.core.core.client.settings.redis

import dev.slne.surf.core.core.client.settings.platform.SettingsPlatform
import dev.slne.surf.core.core.client.settings.service.SettingsService
import dev.slne.surf.redis.event.OnRedisEvent

/**
 * Keeps the per-server settings caches of every platform in sync with changes made elsewhere.
 * Subscribed by [dev.slne.surf.core.core.client.SurfCoreClient.load].
 */
object SettingsRedisListener {
    @OnRedisEvent
    fun onPlayerSettingChanged(event: PlayerSettingChangedRedisEvent) {
        SettingsService.applySavedSetting(event.playerUuid, event.settingName, event.value)
    }

    @OnRedisEvent
    fun onSettingsRegistered(event: SettingsRegisteredRedisEvent) {
        SettingsPlatform.launchAsync {
            SettingsService.refreshSettings()
        }
    }
}
