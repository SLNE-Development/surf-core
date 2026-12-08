package dev.slne.surf.core.core.client.essentials.logic

import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class EssentialsLogicTest {
    @Test
    fun `points for the next level follow the vanilla curve`() {
        assertEquals(7, ExperienceMath.pointsForNextLevel(0))
        assertEquals(35, ExperienceMath.pointsForNextLevel(14))
        assertEquals(37, ExperienceMath.pointsForNextLevel(15))
        assertEquals(112, ExperienceMath.pointsForNextLevel(30))
        assertEquals(121, ExperienceMath.pointsForNextLevel(31))
    }

    @Test
    fun `total points at a level match the vanilla totals`() {
        assertEquals(0, ExperienceMath.totalPointsAtLevel(0))
        assertEquals(352, ExperienceMath.totalPointsAtLevel(16))
        assertEquals(1395, ExperienceMath.totalPointsAtLevel(30))
    }

    @Test
    fun `adding points carries over into levels and back`() {
        assertEquals(ExperienceMath.State(1, 3), ExperienceMath.addPoints(ExperienceMath.State(0, 5), 5))
        assertEquals(ExperienceMath.State(0, 5), ExperienceMath.addPoints(ExperienceMath.State(1, 3), -5))
        assertEquals(ExperienceMath.State(0, 0), ExperienceMath.addPoints(ExperienceMath.State(2, 0), -1000))
        assertEquals(ExperienceMath.State(30, 0), ExperienceMath.fromTotal(1395))
    }

    @Test
    fun `set points is refused when one target cannot hold them`() {
        assertTrue(ExperienceMath.pointsFitAll(listOf(0, 15), 6))
        assertFalse(ExperienceMath.pointsFitAll(listOf(15, 0), 7))
        assertTrue(ExperienceMath.pointsFitAll(emptyList(), 1000))
    }

    @Test
    fun `cooldowns drop expired entries when a new one is recorded`() {
        val cooldowns = mutableMapOf("old" to 0L, "recent" to 900L)

        cooldowns.recordCooldown("new", now = 1000L, cooldownMillis = 500L)

        assertEquals(mapOf("recent" to 900L, "new" to 1000L), cooldowns)
    }

    @Test
    fun `levels never drop below zero`() {
        assertEquals(0, ExperienceMath.addLevels(3, -10))
        assertEquals(13, ExperienceMath.addLevels(3, 10))
    }

    @Test
    fun `progress and points convert both ways`() {
        assertEquals(4, ExperienceMath.progressToPoints(1, ExperienceMath.pointsToProgress(1, 4)))
        assertEquals(0, ExperienceMath.progressToPoints(0, 0f))
        assertEquals(6, ExperienceMath.progressToPoints(0, 1f))
    }

    @Test
    fun `give splits into full stacks and a rest`() {
        assertEquals(listOf(64, 64, 2), splitIntoStacks(130, 64))
        assertEquals(listOf(1), splitIntoStacks(1, 1))
        assertEquals(listOf(16, 4), splitIntoStacks(20, 16))
        assertEquals(emptyList(), splitIntoStacks(0, 64))
    }

    @Test
    fun `clear takes at most max count`() {
        assertEquals(listOf(10, 0, 5), itemsToRemove(listOf(10, 0, 5), null))
        assertEquals(listOf(10, 0, 2), itemsToRemove(listOf(10, 0, 5), 12))
        assertEquals(listOf(0, 0, 0), itemsToRemove(listOf(10, 0, 5), 0))
    }

    @Test
    fun `top standing y is above the highest solid block`() {
        val solid = setOf(-64, 10, 70)
        assertEquals(71, topStandingY(-64, 319) { it in solid })
        assertEquals(-63, topStandingY(-64, 5) { it in solid })
        assertNull(topStandingY(-64, 319) { false })
    }

    @Test
    fun `named time skips forward`() {
        assertEquals(500, ticksUntilTimeOfDay(500, 1000))
        assertEquals(23_000, ticksUntilTimeOfDay(2000, 1000))
        assertEquals(0, ticksUntilTimeOfDay(24_000 + 6000, 6000))
    }

    @Test
    fun `durations parse with units and infinite`() {
        assertEquals(Duration.ofSeconds(30), parseDuration("30s"))
        assertEquals(Duration.ofMinutes(5), parseDuration("5m"))
        assertEquals(Duration.ofDays(14), parseDuration("2w"))
        assertEquals(INFINITE_DURATION, parseDuration("infinite"))
        assertNull(parseDuration("5x"))
        assertNull(parseDuration("-5s"))
    }

    @Test
    fun `durations are case-insensitive and never overflow`() {
        assertEquals(Duration.ofMinutes(5), parseDuration(" 5M "))
        assertEquals(INFINITE_DURATION, parseDuration("INFINITE"))
        assertNull(parseDuration("99999999999999999w"))
        assertNull(parseDuration("9223372036854775807s"))
    }

    @Test
    fun `infinite is negative and converts without overflow`() {
        assertTrue(INFINITE_DURATION.isNegative)
        assertEquals(-1000L, INFINITE_DURATION.toMillis())
    }

    @Test
    fun `infinite can be refused`() {
        assertNull(parseDuration("infinite", allowInfinite = false))
        assertEquals(Duration.ofHours(1), parseDuration("1h", allowInfinite = false))
    }

    @Test
    fun `signed ticks parse vanilla time syntax`() {
        assertEquals(100, parseSignedTicks("100"))
        assertEquals(-100, parseSignedTicks("-100t"))
        assertEquals(100, parseSignedTicks("5s"))
        assertEquals(36_000, parseSignedTicks("1.5d"))
        assertNull(parseSignedTicks("abc"))
        assertNull(parseSignedTicks("999999999d"))
    }

    @Test
    fun `countdowns list every non-zero part`() {
        assertEquals(
            listOf("common.time.hours" to 1L, "common.time.minutes" to 5L),
            Duration.ofMinutes(65).countdownParts(),
        )
        assertEquals(listOf("common.time.days" to 2L), Duration.ofDays(2).countdownParts())
        assertEquals(listOf("essentials.duration.seconds" to 1L), Duration.ofSeconds(1).countdownParts())
        assertEquals(listOf("essentials.duration.milliseconds" to 500L), Duration.ofMillis(500).countdownParts())
        assertNull(INFINITE_DURATION.countdownParts())
    }

    @Test
    fun `restart announcements follow the old thresholds`() {
        assertTrue(shouldAnnounceRestart(60, 60))
        assertTrue(shouldAnnounceRestart(30, 60))
        assertTrue(shouldAnnounceRestart(5, 60))
        assertFalse(shouldAnnounceRestart(59, 60))
        assertFalse(shouldAnnounceRestart(0, 60))
        assertTrue(shouldAnnounceRestart(900, 1800))
    }

    @Test
    fun `restart announcements use the configured steps`() {
        assertFalse(shouldAnnounceRestart(30, 60, steps = listOf(10L)))
        assertTrue(shouldAnnounceRestart(10, 60, steps = listOf(10L)))
        // Halving above 100: 400 -> 200 -> 100.
        assertTrue(shouldAnnounceRestart(200, 400, halvingAboveSeconds = 100, steps = emptyList()))
        assertTrue(shouldAnnounceRestart(100, 400, halvingAboveSeconds = 100, steps = emptyList()))
        assertFalse(shouldAnnounceRestart(50, 400, halvingAboveSeconds = 100, steps = emptyList()))
    }

    @Test
    fun `countdown thresholds leave out the start and the end`() {
        val thresholds = countdownThresholds(60)
        assertFalse(60L in thresholds)
        assertFalse(0L in thresholds)
        assertEquals(setOf(30L, 15L, 10L, 5L, 3L, 2L, 1L), thresholds)
        assertEquals(setOf(600L, 300L, 180L, 120L, 60L, 30L, 15L, 10L, 5L, 3L, 2L, 1L), countdownThresholds(1200))
    }

    @Test
    fun `words wrap at the width`() {
        assertEquals(listOf("aaa bbb", "ccc"), wrapWords("aaa bbb ccc", 7))
        assertEquals(listOf("averyveryverylongword"), wrapWords("averyveryverylongword", 5))
        assertEquals(listOf(""), wrapWords("", 50))
    }

    @Test
    fun `tools step through their tiers`() {
        assertEquals("stone_sword", upgradedItemKey("minecraft:wooden_sword"))
        assertEquals("chainmail_helmet", upgradedItemKey("leather_helmet"))
        assertEquals("netherite_ingot", upgradedItemKey("diamond"))
        assertNull(upgradedItemKey("netherite_pickaxe"))
        assertEquals("bucket", downgradedItemKey("water_bucket"))
        assertNull(downgradedItemKey("wooden_hoe"))
        assertNull(upgradedItemKey("stone"))
    }
}
