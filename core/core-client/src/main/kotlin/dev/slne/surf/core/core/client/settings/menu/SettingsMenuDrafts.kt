package dev.slne.surf.core.core.client.settings.menu

import dev.slne.surf.core.api.settings.setting.PlayerSetting
import dev.slne.surf.core.core.client.command.runServiceAction
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.settings.command.SettingsCommandMessages
import dev.slne.surf.core.core.client.settings.platform.SettingsPlatform
import dev.slne.surf.core.core.client.settings.service.SettingsService
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.audience.Audience

/**
 * The settings players changed in the settings menu. They are only stored once the player closes
 * the menu, so clicking through the options of a setting costs no request.
 */
object SettingsMenuDrafts {
    private val drafts = ConcurrentHashMap<UUID, ConcurrentHashMap<String, PlayerSetting>>()

    /**
     * The settings of [category] with the values of [playerUuid], in display order. A setting
     * whose stored default is none of its menu options (a default from an older version still in
     * the database) is shown too; [currentOption] maps it to the first option.
     */
    fun categorySettings(playerUuid: UUID, category: SettingCategory): List<PlayerSetting> =
        SettingsService.getLoadedSettingsWithDefaults(playerUuid)
            .filter { playerSetting -> settingKeyMappings[playerSetting.setting.name]?.category == category }
            .sortedBy { settingKeyMappings.keys.indexOf(it.setting.name) }

    /**
     * The option [playerUuid] sees selected for [playerSetting], including changes not yet saved.
     * A stored value that is none of the options shows as the option of the default value.
     */
    fun currentOption(
        playerUuid: UUID,
        playerSetting: PlayerSetting,
        display: SettingKeyDisplay,
    ): SettingOption {
        val value = drafts[playerUuid]?.get(playerSetting.setting.name)?.settingValue
            ?: playerSetting.settingValue

        return display.optionOf(value) { name -> currentValue(playerUuid, name) }
            ?: display.optionOf(value)
            ?: display.optionOf(playerSetting.setting.defaultValue)
            ?: display.options.first()
    }

    /** The value of [settingName] for [playerUuid], including changes not yet saved. */
    private fun currentValue(playerUuid: UUID, settingName: String): String? =
        drafts[playerUuid]?.get(settingName)?.settingValue
            ?: SettingsService.getSettingValueOrDefault(playerUuid, settingName)

    /**
     * Selects the option after the current one of [playerSetting] for [playerUuid], together with
     * the values of other settings it is linked to ([SettingOption.linkedValues]).
     */
    fun selectNext(playerUuid: UUID, playerSetting: PlayerSetting, display: SettingKeyDisplay) {
        val next = display.nextOption(currentOption(playerUuid, playerSetting, display))
        val playerDrafts = drafts.computeIfAbsent(playerUuid) { ConcurrentHashMap() }

        playerDrafts[playerSetting.setting.name] = PlayerSetting(playerSetting.setting, next.value)
        for ((name, value) in next.linkedValues) {
            val linked = SettingsService.getSettingByName(name) ?: continue
            playerDrafts[name] = PlayerSetting(linked, value)
        }
    }

    /**
     * Saves the changes of [playerUuid] in one call; called when they close the menu. They are
     * forgotten once stored; if the microservice cannot be reached, [audience] hears about it and
     * the changes stay as drafts (shown in the menu, saved with the next close). While the values
     * of [playerUuid] are not loaded on this server nothing is saved, because the drafts were made
     * from the defaults.
     */
    fun save(playerUuid: UUID, audience: Audience) {
        val changedSettings = drafts.remove(playerUuid) ?: return
        if (changedSettings.isEmpty()) return

        if (!SettingsService.isCached(playerUuid)) {
            audience.sendTranslated(SettingsCommandMessages.NOT_LOADED_KEY)
            return
        }

        SettingsPlatform.launchAsync {
            val saved = runServiceAction(audience) {
                SettingsService.savePlayerSettings(playerUuid, changedSettings.values)
            }

            if (!saved) {
                val current = drafts.computeIfAbsent(playerUuid) { ConcurrentHashMap() }
                for ((name, setting) in changedSettings) {
                    current.putIfAbsent(name, setting)
                }
            }
        }
    }

    /** Forgets the unsaved changes of [playerUuid] (they left). */
    fun discard(playerUuid: UUID) {
        drafts.remove(playerUuid)
    }
}
