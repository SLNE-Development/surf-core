package dev.slne.surf.core.core.client.essentials.logic

import java.time.Duration

/*
 * Pure logic of the essentials commands, shared by Paper and Minestom (and the proxy's
 * maintenance countdown) and kept free of server state so it can be unit tested once for every
 * platform. Formerly copied per platform, with drift (see docs/essentials-vanilla-parity.md,
 * "Platform parity").
 */

/** Vanilla's experience curve: level, progress points within it and the conversions. */
object ExperienceMath {
    /** The points needed to go from [level] to the next level (vanilla `getXpNeededForNextLevel`). */
    fun pointsForNextLevel(level: Int): Int = when {
        level >= 30 -> 112 + (level - 30) * 9
        level >= 15 -> 37 + (level - 15) * 5
        else -> 7 + level * 2
    }

    /** The total points needed to reach [level] from level 0. */
    fun totalPointsAtLevel(level: Int): Long {
        var total = 0L
        for (l in 0 until level) total += pointsForNextLevel(l)
        return total
    }

    /** The points within the current level a [progress] (0..1) stands for. */
    fun progressToPoints(level: Int, progress: Float): Int =
        Math.round(progress * pointsForNextLevel(level)).coerceIn(0, pointsForNextLevel(level) - 1)

    fun pointsToProgress(level: Int, points: Int): Float =
        (points.toFloat() / pointsForNextLevel(level)).coerceIn(0f, 1f)

    /**
     * Whether `/experience set <n> points` may set [points] at every one of [levels]: vanilla refuses
     * more points than the current level holds, and the command changes no target unless all fit.
     */
    fun pointsFitAll(levels: Iterable<Int>, points: Int): Boolean = levels.all { points < pointsForNextLevel(it) }

    /** A player's experience as level and points within that level. */
    data class State(val level: Int, val points: Int)

    /** The state after adding [amount] points (negative removes), never below level 0 and 0 points. */
    fun addPoints(state: State, amount: Int): State {
        val total = (totalPointsAtLevel(state.level) + state.points + amount).coerceAtLeast(0)
        return fromTotal(total)
    }

    /** The level and the points within it that [total] points are. */
    fun fromTotal(total: Long): State {
        var level = 0
        var rest = total
        while (rest >= pointsForNextLevel(level)) {
            rest -= pointsForNextLevel(level)
            level++
        }
        return State(level, rest.toInt())
    }

    /** The level after adding [amount] levels (negative removes), never below 0. */
    fun addLevels(level: Int, amount: Int): Int =
        (level.toLong() + amount).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
}

/** Splits [count] items into stacks of at most [maxStackSize]. */
fun splitIntoStacks(count: Int, maxStackSize: Int): List<Int> {
    require(maxStackSize > 0) { "maxStackSize must be positive" }
    if (count <= 0) return emptyList()
    val stacks = ArrayList<Int>(count / maxStackSize + 1)
    var left = count
    while (left > 0) {
        val stack = minOf(left, maxStackSize)
        stacks += stack
        left -= stack
    }
    return stacks
}

/**
 * How many items to take from each slot of [amounts] (matching slots only, others 0) so that at
 * most [maxCount] items are removed in total; `null` removes everything.
 */
fun itemsToRemove(amounts: List<Int>, maxCount: Int?): List<Int> {
    var budget = maxCount ?: Int.MAX_VALUE
    return amounts.map { amount ->
        val take = minOf(amount, budget)
        budget -= take
        take
    }
}

/**
 * The y a player stands on at the top of a column: one above the highest block in [minY]..[maxY]
 * (inclusive, scanned downwards) for which [isSolid] is true, or `null` if the column is empty.
 */
fun topStandingY(minY: Int, maxY: Int, isSolid: (Int) -> Boolean): Int? {
    for (y in maxY downTo minY) {
        if (isSolid(y)) return y + 1
    }
    return null
}

/** The ticks to skip forward from [current] to the next time of day [target] (both in ticks). */
fun ticksUntilTimeOfDay(current: Long, target: Long): Long {
    val now = Math.floorMod(current, 24_000L)
    val goal = Math.floorMod(target, 24_000L)
    return if (goal >= now) goal - now else 24_000L - now + goal
}

private val durationPattern = Regex("^(?:(\\d+)([smhdw])|infinite)$")

/**
 * What `infinite` parses to. Negative, so it never passes an "at least n seconds" check, and small
 * enough that converting it to millis or ticks cannot overflow. (Minestom used
 * `Duration.ofSeconds(Long.MAX_VALUE)`, whose `toMillis()` throws.)
 */
val INFINITE_DURATION: Duration = Duration.ofSeconds(-1)

/**
 * Parses an essentials duration such as `30s`, `5m`, `2h`, `1d`, `1w` (case-insensitive) or, if
 * [allowInfinite], `infinite` (which is [INFINITE_DURATION]); `null` when the input is invalid or
 * the value does not fit into a duration in milliseconds.
 */
fun parseDuration(input: String, allowInfinite: Boolean = true): Duration? {
    val match = durationPattern.matchEntire(input.trim().lowercase()) ?: return null
    if (match.value == "infinite") return INFINITE_DURATION.takeIf { allowInfinite }

    val (valueText, unit) = match.destructured
    val value = valueText.toLongOrNull() ?: return null
    val secondsPerUnit = when (unit) {
        "s" -> 1L
        "m" -> 60L
        "h" -> 3_600L
        "d" -> 86_400L
        "w" -> 604_800L
        else -> return null
    }
    return try {
        Duration.ofSeconds(Math.multiplyExact(value, secondsPerUnit)).also { it.toMillis() }
    } catch (_: ArithmeticException) {
        null
    }
}

private val timePattern = Regex("^(-?\\d+(?:\\.\\d+)?)([dst]?)$")

/**
 * Parses vanilla's time syntax with a sign (`-5s`, `1d`, `100`): a number of ticks, seconds (`s`,
 * 20 ticks) or days (`d`, 24000 ticks); `null` when the input is invalid or out of the int range.
 */
fun parseSignedTicks(input: String): Int? {
    val match = timePattern.matchEntire(input.trim().lowercase()) ?: return null
    val (numberText, unit) = match.destructured
    val number = numberText.toDoubleOrNull() ?: return null
    val factor = when (unit) {
        "d" -> 24_000.0
        "s" -> 20.0
        else -> 1.0
    }
    val ticks = Math.round(number * factor)
    return ticks.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()
}

/**
 * The parts of a countdown text such as "1 Stunde, 5 Minuten": every non-zero part down to seconds
 * as (translation key with a `count` plural, count), or the milliseconds when there is no whole
 * second; `null` for [INFINITE_DURATION] and every other negative duration (unlimited).
 */
fun Duration.countdownParts(): List<Pair<String, Long>>? {
    if (isNegative) return null

    var millis = toMillis()
    val days = millis / 86_400_000
    millis %= 86_400_000
    val hours = millis / 3_600_000
    millis %= 3_600_000
    val minutes = millis / 60_000
    millis %= 60_000
    val seconds = millis / 1000
    millis %= 1000

    return listOf(
        "common.time.days" to days,
        "common.time.hours" to hours,
        "common.time.minutes" to minutes,
        "essentials.duration.seconds" to seconds,
    ).filter { (_, value) -> value > 0 }.ifEmpty {
        if (millis > 0) listOf("essentials.duration.milliseconds" to millis) else emptyList()
    }
}

/** The remaining seconds below which countdowns are announced at fixed steps, see [countdownThresholds]. */
const val DEFAULT_HALVING_ABOVE_SECONDS = 600L

/** The fixed announcement steps of countdowns, see [countdownThresholds]. */
val DEFAULT_COUNTDOWN_STEPS: List<Long> = listOf(300L, 180L, 120L, 60L, 30L, 15L, 10L, 5L, 3L, 2L, 1L)

/**
 * The remaining seconds at which a countdown of [totalSeconds] is announced: every halving of
 * [totalSeconds] while it is above [halvingAboveSeconds], then every one of [steps] below
 * [totalSeconds]. Shared by `/restart` (Paper and Minestom, configurable via
 * [dev.slne.surf.core.core.client.essentials.config.RestartConfig]) and the maintenance countdown
 * of the proxy (defaults).
 */
fun countdownThresholds(
    totalSeconds: Long,
    halvingAboveSeconds: Long = DEFAULT_HALVING_ABOVE_SECONDS,
    steps: List<Long> = DEFAULT_COUNTDOWN_STEPS,
): Set<Long> {
    val thresholds = mutableSetOf<Long>()
    var current = totalSeconds
    while (current > halvingAboveSeconds && current > 0) {
        current /= 2
        thresholds.add(current)
    }
    steps.filterTo(thresholds) { it < totalSeconds }
    return thresholds
}

/**
 * Whether the restart countdown announces [remainingSeconds] of [totalSeconds] in chat: its start,
 * then every [countdownThresholds] value; never at or below zero.
 */
fun shouldAnnounceRestart(
    remainingSeconds: Long,
    totalSeconds: Long,
    halvingAboveSeconds: Long = DEFAULT_HALVING_ABOVE_SECONDS,
    steps: List<Long> = DEFAULT_COUNTDOWN_STEPS,
): Boolean {
    if (remainingSeconds <= 0) return false
    if (remainingSeconds == totalSeconds) return true
    return remainingSeconds in countdownThresholds(totalSeconds, halvingAboveSeconds, steps)
}

/** Wraps [text] at word boundaries into lines of at most [width] characters (longer words stay whole). */
fun wrapWords(text: String, width: Int): List<String> {
    val lines = mutableListOf<String>()
    val line = StringBuilder()
    for (word in text.split(' ').filter { it.isNotEmpty() }) {
        if (line.isNotEmpty() && line.length + 1 + word.length > width) {
            lines += line.toString()
            line.clear()
        }
        if (line.isNotEmpty()) line.append(' ')
        line.append(word)
    }
    if (line.isNotEmpty() || lines.isEmpty()) lines += line.toString()
    return lines
}

private val toolTiers = listOf("wooden", "stone", "iron", "golden", "diamond", "netherite")
private val armorTiers = listOf("leather", "chainmail", "iron", "golden", "diamond", "netherite")
private val toolKinds = listOf("sword", "pickaxe", "axe", "shovel", "hoe")
private val armorKinds = listOf("helmet", "chestplate", "leggings", "boots")

private val upgradeChains: List<List<String>> = buildList {
    add(listOf("iron_ingot", "gold_ingot", "diamond", "netherite_ingot"))
    for (kind in toolKinds) add(toolTiers.map { "${it}_$kind" })
    for (kind in armorKinds) add(armorTiers.map { "${it}_$kind" })
    add(listOf("bucket", "water_bucket", "lava_bucket", "milk_bucket"))
}

/** The item key path one tier above [key] for `/surfcore essentials tool upgrade`. */
fun upgradedItemKey(key: String): String? = stepItemKey(key, +1)

/** The item key path one tier below [key] for `/surfcore essentials tool downgrade`. */
fun downgradedItemKey(key: String): String? = stepItemKey(key, -1)

private fun stepItemKey(key: String, step: Int): String? {
    val path = key.removePrefix("minecraft:")
    for (chain in upgradeChains) {
        val index = chain.indexOf(path)
        if (index >= 0) return chain.getOrNull(index + step)
    }
    return null
}

/**
 * Records [now] as the last use of [key] and drops every entry older than [cooldownMillis], so the map
 * holds only the players whose cooldown still runs.
 */
fun <K> MutableMap<K, Long>.recordCooldown(key: K, now: Long, cooldownMillis: Long) {
    values.removeIf { now - it >= cooldownMillis }
    this[key] = now
}
