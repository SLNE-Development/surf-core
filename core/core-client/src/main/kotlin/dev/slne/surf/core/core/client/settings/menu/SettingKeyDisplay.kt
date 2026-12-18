package dev.slne.surf.core.core.client.settings.menu

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.key.Key

/**
 * How a setting is shown in the settings menu. Its texts are the translation keys
 * `settings.setting.<id>.name` and `settings.setting.<id>.description`.
 *
 * @property id the part of the translation keys naming this setting (`chat-pings`)
 * @property icon the key of the item type shown for this setting
 * @property options the values a player can pick, in the order a click cycles through them
 */
data class SettingKeyDisplay(
    val id: String,
    val icon: Key,
    val category: SettingCategory,
    val options: List<SettingOption> = BOOLEAN_OPTIONS,
) {
    init {
        require(options.isNotEmpty()) { "Setting $id has no options" }
    }

    val nameKey get() = "settings.setting.$id.name"
    val descriptionKey get() = "settings.setting.$id.description"

    /** The name of this setting in [language], as plain text. */
    fun displayName(language: String) = SurfTranslations.translator.raw(nameKey, language)

    /** The description of this setting in [language], as plain text. */
    fun description(language: String) = SurfTranslations.translator.raw(descriptionKey, language)

    /** The option [value] stands for (ignoring case), or `null` if it is none of [options]. */
    fun optionOf(value: String): SettingOption? =
        options.firstOrNull { it.value.equals(value, ignoreCase = true) }

    /**
     * The option [value] stands for (ignoring case) whose [SettingOption.linkedValues] all match
     * [valueOf] (the current value of another setting by name), or `null` if there is none.
     */
    fun optionOf(value: String, valueOf: (settingName: String) -> String?): SettingOption? =
        options.firstOrNull { option ->
            option.value.equals(value, ignoreCase = true) &&
                    option.linkedValues.all { (name, linked) -> valueOf(name).equals(linked, ignoreCase = true) }
        }

    /** The value after [value] in [options], wrapping around; the first option for unknown values. */
    fun nextValue(value: String): String {
        val index = options.indexOfFirst { it.value.equals(value, ignoreCase = true) }
        return options[(index + 1) % options.size].value
    }

    /** The option after [option] in [options], wrapping around; the first option for unknown ones. */
    fun nextOption(option: SettingOption): SettingOption = options[(options.indexOf(option) + 1) % options.size]

    companion object {
        /** The options of a setting that is either on or off. */
        val BOOLEAN_OPTIONS = listOf(
            SettingOption("true", "settings.option.enabled"),
            SettingOption("false", "settings.option.disabled"),
        )
    }
}

/**
 * One value a setting can take in the settings menu.
 *
 * @property value the stored value
 * @property labelKey the translation key of the name players see for it
 * @property linkedValues values of other settings (by name) this option also stands for: it is
 * shown as selected only while they have these values, and selecting it stores them too. Lets one
 * menu entry cover several settings, such as private messages on, friends only or off.
 */
data class SettingOption(
    val value: String,
    val labelKey: String,
    val linkedValues: Map<String, String> = emptyMap(),
) {
    /** The name of this option in [language], as plain text. */
    fun label(language: String) = SurfTranslations.translator.raw(labelKey, language)
}
