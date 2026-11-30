package dev.slne.surf.core.paper.deathmessages.hook

import dev.slne.surf.core.api.settings.SurfSettingsApi
import dev.slne.surf.core.api.settings.setting.SettingKeys
import java.util.*

object SettingsHook {
    fun hasDeathMessagesEnabled(playerUuid: UUID) =
        SurfSettingsApi.getSettingValue(playerUuid, SettingKeys.CHAT_DEATH_MESSAGES)
}