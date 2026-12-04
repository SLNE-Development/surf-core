package dev.slne.surf.core.api.settings.setting

import net.kyori.adventure.key.Key

/**
 * A typesafe setting key that associates a namespaced key with a specific value type.
 *
 * @param T the type of the setting value
 * @param key the namespaced key identifying this setting
 * @param defaultValue the default value for this setting
 * @param serializer converts a value of type [T] to a [String]
 * @param deserializer converts a [String] back to a value of type [T]
 */
public class SettingKey<T : Any>(
    public val key: Key,
    public val defaultValue: T,
    public val serializer: (T) -> String,
    public val deserializer: (String) -> T
) {
    /**
     * The string representation of the key, used for storage.
     */
    public val name: String = key.asString()

    public fun serialize(value: T): String = serializer(value)
    public fun deserialize(value: String): T = deserializer(value)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SettingKey<*>) return false
        return key == other.key
    }

    override fun hashCode(): Int = key.hashCode()
    override fun toString(): String = "SettingKey($key)"

    public companion object {
        /**
         * Creates a [SettingKey] for [Boolean] values.
         */
        public fun ofBoolean(key: Key, defaultValue: Boolean = false): SettingKey<Boolean> =
            SettingKey(key, defaultValue, { it.toString() }, { it.toBoolean() })

        /**
         * Creates a [SettingKey] for [Int] values.
         */
        public fun ofInt(key: Key, defaultValue: Int = 0): SettingKey<Int> =
            SettingKey(key, defaultValue, { it.toString() }, { it.toInt() })

        /**
         * Creates a [SettingKey] for [Double] values.
         */
        public fun ofDouble(key: Key, defaultValue: Double = 0.0): SettingKey<Double> =
            SettingKey(key, defaultValue, { it.toString() }, { it.toDouble() })

        /**
         * Creates a [SettingKey] for [String] values.
         */
        public fun ofString(key: Key, defaultValue: String = ""): SettingKey<String> =
            SettingKey(key, defaultValue, { it }, { it })

        /**
         * Creates a [SettingKey] for the constants of the enum [E], stored by name. A stored value
         * that names no constant of [E] reads as [defaultValue].
         */
        public inline fun <reified E : Enum<E>> ofEnum(key: Key, defaultValue: E): SettingKey<E> =
            SettingKey(
                key,
                defaultValue,
                { it.name },
                { value ->
                    enumValues<E>().firstOrNull { it.name.equals(value, ignoreCase = true) }
                        ?: defaultValue
                },
            )
    }
}

