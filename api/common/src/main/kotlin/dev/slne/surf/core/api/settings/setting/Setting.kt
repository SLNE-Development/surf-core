package dev.slne.surf.core.api.settings.setting

import kotlinx.serialization.Serializable

@Serializable
public data class Setting(
    val name: String,
    val defaultValue: String
) {
    public fun isBoolean(): Boolean = defaultValue.equals("true", ignoreCase = true) || defaultValue.equals(
        "false",
        ignoreCase = true
    )

    public fun isInt(): Boolean = defaultValue.toIntOrNull() != null
    public fun isDouble(): Boolean = defaultValue.toDoubleOrNull() != null
    public fun isString(): Boolean = !isBoolean() && !isInt() && !isDouble()
}
