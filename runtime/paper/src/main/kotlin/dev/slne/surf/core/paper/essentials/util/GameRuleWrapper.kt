package dev.slne.surf.core.paper.essentials.util

import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import org.bukkit.GameRule

object GameRuleWrapper {
    private val registry by lazy { RegistryAccess.registryAccess().getRegistry(RegistryKey.GAME_RULE) }

    fun all(): List<GameRule<*>> = registry.toList()

    /** Finds a rule by `keep_inventory` or `minecraft:keep_inventory`. */
    fun getByKey(key: String): GameRule<*>? {
        val normalized = normalizeGameRuleKey(key) ?: return null
        return registry.firstOrNull { it.key.asString() == normalized }
    }

    /**
     * Normalises a game rule key as vanilla's command accepts it: lower case, `minecraft:` when no
     * namespace is given (26.x rules are snake_case registry keys such as `keep_inventory`).
     * `null` for blank input.
     */
    fun normalizeGameRuleKey(input: String): String? {
        val trimmed = input.trim().lowercase()
        if (trimmed.isEmpty()) return null
        return if (':' in trimmed) trimmed else "minecraft:$trimmed"
    }

    /** The literals vanilla registers for a rule: the bare key for `minecraft:` rules, and the full key. */
    fun commandLiterals(namespacedKey: String): List<String> {
        val (namespace, key) = namespacedKey.split(':', limit = 2).let {
            if (it.size == 2) it[0] to it[1] else "minecraft" to it[0]
        }
        return if (namespace == "minecraft") listOf(key, "$namespace:$key") else listOf("$namespace:$key")
    }

    /**
     * Bounds of the integer rules as in the vanilla 26.3 command tree; rules not listed are
     * unbounded.
     */
    private val INTEGER_BOUNDS = mapOf(
        "minecraft:fire_spread_radius_around_player" to -1..Int.MAX_VALUE,
        "minecraft:max_block_modifications" to 1..Int.MAX_VALUE,
        "minecraft:max_command_forks" to 0..Int.MAX_VALUE,
        "minecraft:max_command_sequence_length" to 0..Int.MAX_VALUE,
        "minecraft:max_entity_cramming" to 0..Int.MAX_VALUE,
        "minecraft:max_minecart_speed" to 1..1000,
        "minecraft:max_snow_accumulation_height" to 0..8,
        "minecraft:players_nether_portal_creative_delay" to 0..Int.MAX_VALUE,
        "minecraft:players_nether_portal_default_delay" to 0..Int.MAX_VALUE,
        "minecraft:players_sleeping_percentage" to 0..Int.MAX_VALUE,
        "minecraft:random_tick_speed" to 0..Int.MAX_VALUE,
        "minecraft:respawn_radius" to 0..Int.MAX_VALUE,
    )

    fun integerBounds(namespacedKey: String): IntRange =
        INTEGER_BOUNDS[normalizeGameRuleKey(namespacedKey)] ?: Int.MIN_VALUE..Int.MAX_VALUE
}
