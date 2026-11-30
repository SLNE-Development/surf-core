package dev.slne.surf.core.paper.essentials.util

import dev.slne.surf.core.paper.essentials.command.EFFECT_MAX_AMPLIFIER
import dev.slne.surf.core.paper.essentials.command.EFFECT_MAX_SECONDS
import dev.slne.surf.core.paper.essentials.command.argument.INFINITE_DURATION
import dev.slne.surf.core.paper.essentials.command.argument.parseDuration
import dev.slne.surf.core.paper.essentials.command.effectDurationTicks
import dev.slne.surf.core.paper.essentials.util.weather.WeatherType
import java.time.Duration
import kotlin.random.Random
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VanillaParityUtilTest {

    // gamerule

    @Test
    fun `bare and namespaced gamerule keys normalise to the registry key`() {
        assertEquals("minecraft:keep_inventory", GameRuleWrapper.normalizeGameRuleKey("keep_inventory"))
        assertEquals("minecraft:keep_inventory", GameRuleWrapper.normalizeGameRuleKey("minecraft:keep_inventory"))
        assertEquals("minecraft:keep_inventory", GameRuleWrapper.normalizeGameRuleKey(" KEEP_INVENTORY "))
        assertEquals("custom:rule", GameRuleWrapper.normalizeGameRuleKey("custom:rule"))
        assertNull(GameRuleWrapper.normalizeGameRuleKey(""))
    }

    @Test
    fun `vanilla rules get a bare and a namespaced literal`() {
        assertEquals(listOf("pvp", "minecraft:pvp"), GameRuleWrapper.commandLiterals("minecraft:pvp"))
        assertEquals(listOf("custom:rule"), GameRuleWrapper.commandLiterals("custom:rule"))
    }

    @Test
    fun `integer gamerules use the vanilla bounds`() {
        assertEquals(1..1000, GameRuleWrapper.integerBounds("max_minecart_speed"))
        assertEquals(0..8, GameRuleWrapper.integerBounds("minecraft:max_snow_accumulation_height"))
        assertEquals(-1..Int.MAX_VALUE, GameRuleWrapper.integerBounds("fire_spread_radius_around_player"))
        assertEquals(Int.MIN_VALUE..Int.MAX_VALUE, GameRuleWrapper.integerBounds("custom:rule"))
    }

    // weather

    @Test
    fun `weather default durations match vanilla`() {
        assertEquals(12_000..180_000, WeatherType.CLEAR.defaultDurationTicks)
        assertEquals(12_000..24_000, WeatherType.RAIN.defaultDurationTicks)
        assertEquals(3_600..15_600, WeatherType.THUNDER.defaultDurationTicks)

        val random = Random(42)
        for (type in WeatherType.entries) {
            repeat(1000) { assertTrue(type.sampleDefaultDuration(random) in type.defaultDurationTicks) }
        }
    }

    // duration argument

    @Test
    fun `durations parse and infinite does not overflow`() {
        assertEquals(Duration.ofMinutes(5), parseDuration("5m"))
        assertEquals(Duration.ofDays(14), parseDuration("2w"))
        assertEquals(INFINITE_DURATION, parseDuration("infinite"))
        assertTrue(INFINITE_DURATION.isNegative)
        assertEquals(-1000L, INFINITE_DURATION.toMillis())
        assertNull(parseDuration("99999999999999999w"))
        assertNull(parseDuration("5x"))
    }

    // effect

    @Test
    fun `effect durations follow vanilla`() {
        assertEquals(600, effectDurationTicks(null, infinite = false, instant = false))
        assertEquals(200, effectDurationTicks(10, infinite = false, instant = false))
        assertEquals(1, effectDurationTicks(null, infinite = false, instant = true))
        assertEquals(10, effectDurationTicks(10, infinite = false, instant = true))
        assertEquals(-1, effectDurationTicks(null, infinite = true, instant = false))
        assertEquals(20_000_000, effectDurationTicks(EFFECT_MAX_SECONDS, infinite = false, instant = false))
        assertEquals(255, EFFECT_MAX_AMPLIFIER)
    }
}
