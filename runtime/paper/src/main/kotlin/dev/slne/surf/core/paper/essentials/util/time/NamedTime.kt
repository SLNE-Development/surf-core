package dev.slne.surf.core.paper.essentials.util.time

/**
 * The time markers of vanilla's `minecraft:overworld` clock, set by the `minecraft:day` timeline
 * (period [PERIOD_TICKS]). Time markers cannot be read at runtime, so they are hardcoded here.
 * [showInCommands] markers are suggested, the others are accepted but hidden, like vanilla.
 */
enum class NamedTime(
    val key: String,
    val timeName: String,
    val ticks: Long,
    val showInCommands: Boolean = true,
) {
    DAY("minecraft:day", "Tag", 1_000),
    NOON("minecraft:noon", "Mittag", 6_000),
    NIGHT("minecraft:night", "Nacht", 13_000),
    MIDNIGHT("minecraft:midnight", "Mitternacht", 18_000),
    WAKE_UP_FROM_SLEEP("minecraft:wake_up_from_sleep", "Aufwachen", 0, showInCommands = false),
    ROLL_VILLAGE_SIEGE("minecraft:roll_village_siege", "Dorfbelagerung", 18_000, showInCommands = false);

    /** The clock this marker belongs to. */
    val clockKey: String get() = CLOCK_KEY

    /** The period the marker repeats with. */
    val periodTicks: Int get() = PERIOD_TICKS

    /** The total ticks the clock moves to from [totalTicks]. */
    fun resolveTarget(totalTicks: Long): Long = resolveTimeMarkerTarget(totalTicks, ticks, periodTicks)

    companion object {
        const val CLOCK_KEY = "minecraft:overworld"
        const val PERIOD_TICKS = 24_000

        /** The marker with this key (`minecraft:` may be left out), `null` if unknown. */
        fun byKey(key: String): NamedTime? {
            val full = if (':' in key) key else "minecraft:$key"
            return entries.firstOrNull { it.key == full }
        }
    }
}
