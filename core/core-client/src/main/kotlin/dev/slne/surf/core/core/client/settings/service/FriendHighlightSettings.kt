@file:Suppress("DEPRECATION") // FRIEND_HIGHLIGHT_BOLD is what this file keeps in step

package dev.slne.surf.core.core.client.settings.service

import dev.slne.surf.core.api.settings.setting.FriendHighlightStyle
import dev.slne.surf.core.api.settings.setting.PlayerSetting
import dev.slne.surf.core.api.settings.setting.SettingKeys
import java.util.*

/**
 * Keeps the legacy boolean [SettingKeys.FRIEND_HIGHLIGHT_BOLD] and [SettingKeys.FRIEND_HIGHLIGHT_STYLE]
 * in step, so servers that still run an older surf-core (which only know the boolean) and API
 * consumers of the boolean agree with this server.
 *
 * - Saving the style also saves the boolean (`false` exactly for [FriendHighlightStyle.NONE]).
 * - Saving the boolean on this server also saves the style: `false` turns it to
 *   [FriendHighlightStyle.NONE], `true` turns [FriendHighlightStyle.NONE] back to
 *   [FriendHighlightStyle.BOLD] and keeps any other style.
 * - A boolean saved by an older server reaches this server without its style, so the style a
 *   player sees is always read through [effectiveStyle].
 */
internal object FriendHighlightSettings {
    private val bold = SettingKeys.FRIEND_HIGHLIGHT_BOLD
    private val style = SettingKeys.FRIEND_HIGHLIGHT_STYLE

    /** The names of both settings; a change of either may change the [effectiveStyle]. */
    val settingNames: Set<String> = setOf(bold.name, style.name)

    /**
     * The style a player sees their friends in when they chose [chosenStyle] and the legacy
     * boolean is [highlighted]: [FriendHighlightStyle.NONE] if either says so, except that a
     * boolean turned back on by an older server revives [FriendHighlightStyle.BOLD].
     */
    fun effectiveStyle(chosenStyle: FriendHighlightStyle, highlighted: Boolean): FriendHighlightStyle = when {
        !highlighted -> FriendHighlightStyle.NONE
        chosenStyle == FriendHighlightStyle.NONE -> FriendHighlightStyle.BOLD
        else -> chosenStyle
    }

    /**
     * The values to save together with [values] of [playerUuid] so both settings stay in step;
     * empty if [values] contains neither setting or both. [currentValue] answers the value of a
     * setting [playerUuid] has on this server, `null` if their settings are not cached here.
     */
    fun linkedValues(
        playerUuid: UUID,
        values: Map<String, String>,
        currentValue: (playerUuid: UUID, settingName: String) -> String?,
    ): Map<String, String> {
        val savedStyle = values[style.name]
        val savedBold = values[bold.name]
        if ((savedStyle == null) == (savedBold == null)) return emptyMap()

        if (savedStyle != null) {
            val highlighted = style.deserialize(savedStyle) != FriendHighlightStyle.NONE
            return mapOf(bold.name to bold.serialize(highlighted))
        }

        if (!bold.deserialize(savedBold!!)) {
            return mapOf(style.name to style.serialize(FriendHighlightStyle.NONE))
        }

        // Turned back on: only a style that was off needs to change, any other one is kept. If it
        // is unknown here, effectiveStyle already shows the friends in bold.
        val current = currentValue(playerUuid, style.name)?.let(style::deserialize)
        return if (current == FriendHighlightStyle.NONE) {
            mapOf(style.name to style.serialize(FriendHighlightStyle.BOLD))
        } else {
            emptyMap()
        }
    }

    /**
     * [playerSettings] plus their [linkedValues] (as [PlayerSetting]s of the registered settings;
     * a linked setting that is not registered here is left out).
     */
    fun withLinkedValues(
        playerUuid: UUID,
        playerSettings: Collection<PlayerSetting>,
        currentValue: (playerUuid: UUID, settingName: String) -> String?,
    ): Collection<PlayerSetting> {
        val values = playerSettings.associate { it.setting.name to it.settingValue }
        val linked = linkedValues(playerUuid, values, currentValue)
        if (linked.isEmpty()) return playerSettings

        val extra = linked.mapNotNull { (name, value) ->
            SettingsService.getSettingByName(name)?.let { PlayerSetting(setting = it, settingValue = value) }
        }
        return playerSettings + extra
    }
}
