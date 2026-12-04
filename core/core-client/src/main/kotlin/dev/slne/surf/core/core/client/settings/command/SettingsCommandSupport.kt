package dev.slne.surf.core.core.client.settings.command

import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.core.api.settings.setting.PlayerSetting
import dev.slne.surf.core.api.settings.setting.Setting
import dev.slne.surf.core.core.client.command.runServiceAction
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.settings.platform.SettingsPlatform
import dev.slne.surf.core.core.client.settings.service.DeclaredSettings
import dev.slne.surf.core.core.client.settings.service.SettingsService
import java.util.*
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

object SettingsCommandActions {
    /**
     * Toggles [setting] of [playerUuid] and returns the new value; [audience] hears about it if
     * the save cannot reach the microservice. Returns `null` (and tells [audience]) while the
     * values of [playerUuid] are not loaded on this server, because toggling the default would
     * overwrite their stored value with a wrong one.
     */
    fun toggle(playerUuid: UUID, audience: Audience, setting: Setting): String? {
        if (!SettingsService.isCached(playerUuid)) {
            audience.sendTranslated(SettingsCommandMessages.NOT_LOADED_KEY)
            return null
        }

        val playerSetting = getPlayerSetting(playerUuid, setting).copy()
        playerSetting.toggle()
        save(playerUuid, audience, playerSetting)
        return playerSetting.getString()
    }

    /** Sets [setting] of [playerUuid]; [audience] hears about it if the save cannot reach the microservice. */
    fun set(playerUuid: UUID, audience: Audience, setting: Setting, state: Boolean): String =
        setValue(playerUuid, audience, setting, state.toString())

    /** Sets [setting] of [playerUuid] to the stored [value]; [audience] hears about it if the save cannot reach the microservice. */
    fun setValue(playerUuid: UUID, audience: Audience, setting: Setting, value: String): String {
        val playerSetting = getPlayerSetting(playerUuid, setting).copy()
        playerSetting.settingValue = value
        save(playerUuid, audience, playerSetting)
        return playerSetting.getString()
    }

    fun get(playerUuid: UUID, setting: Setting): String =
        getPlayerSetting(playerUuid, setting).getString()

    private fun getPlayerSetting(playerUuid: UUID, setting: Setting): PlayerSetting =
        SettingsService.getSettingForPlayerOrDefault(playerUuid, setting.name)
            ?: error("Setting not found")

    /** Stores the value first; the caches change only once it is stored. */
    private fun save(playerUuid: UUID, audience: Audience, playerSetting: PlayerSetting) {
        SettingsPlatform.launchAsync {
            runServiceAction(audience) {
                SettingsService.savePlayerSetting(playerUuid, playerSetting)
            }
        }
    }
}

/** The messages of `/settings` and `/surfcore settings` (`i18n/settings`), each in a given language. */
object SettingsCommandMessages {
    const val BOOLEAN_ONLY_KEY = "settings.command.boolean-only"
    const val NOT_FOUND_KEY = "settings.command.not-found"
    const val NONE_KEY = "settings.command.none"
    const val NOT_LOADED_KEY = "settings.command.not-loaded"

    fun changed(language: String, settingName: String, value: String): Component =
        SurfTranslations.translate(language, "settings.command.changed", "setting" to settingName, "value" to value)

    fun info(language: String, settingName: String, value: String): Component =
        SurfTranslations.translate(language, "settings.command.info", "setting" to settingName, "value" to value)

    fun refreshed(language: String, settingCount: Int, elapsedMillis: Long): Component =
        SurfTranslations.translate(
            language, "settings.command.refreshed",
            "count" to settingCount.toString(), "millis" to elapsedMillis.toString(),
        )

    /**
     * Every known setting: first those this server declares, then those only stored in the
     * database (created on other servers).
     */
    fun list(language: String, settings: DeclaredSettings): Component = SurfTranslations.translate(
        language, "settings.command.list",
        "declared" to names(language, settings.declared),
        "others" to names(language, settings.others),
    )

    private fun names(language: String, settings: List<Setting>): Component =
        if (settings.isEmpty()) {
            SurfTranslations.translate(language, "settings.command.list-empty")
        } else {
            settings.joinToComponent { SurfTranslations.translate(language, "settings.command.list-entry", "name" to it.name) }
        }
}
