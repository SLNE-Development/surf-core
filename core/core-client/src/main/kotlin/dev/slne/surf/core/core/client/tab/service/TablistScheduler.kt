package dev.slne.surf.core.core.client.tab.service

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.api.tab.placeholder.TabPlaceholder
import dev.slne.surf.core.api.tab.placeholder.UpdateCondition
import dev.slne.surf.core.core.client.tab.platform.TabPlatform
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toKotlinDuration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Schedules tab list refreshes for content that can change without an observable external event.
 *
 * Refreshes are scheduled for templates using the clock, placeholders with an
 * [UpdateCondition.Every] condition, and per-player templates containing placeholders whose changes
 * cannot otherwise be observed.
 *
 * The scheduler always waits for the earliest applicable refresh condition. When no configured
 * template requires periodic updates, it wakes periodically without invalidating anything so that
 * configuration changes can take effect without restarting the scheduler.
 */
object TablistScheduler {

    private val log = logger()

    /**
     * The shortest fallback interval [nextTick] accepts. The config rejects intervals below one
     * second already; this floor keeps a value that slipped past it (or a broken store) from turning
     * the loop into one that never suspends and occupies the thread it runs on.
     */
    internal val MIN_FALLBACK_INTERVAL = 1.seconds

    /**
     * How long the loop waits before it tries again after a pass failed, so that a failure that
     * repeats every pass (a template that no longer parses, for example) cannot spin.
     */
    private val RETRY_AFTER_FAILURE = 5.seconds

    /**
     * Additional delay after the start of a minute before clock-based templates are invalidated.
     *
     * This ensures that the newly started minute is already observable when templates are rendered.
     */
    private val PAST_THE_MINUTE = 100.milliseconds

    /**
     * Polling interval used when no configured template currently requires periodic invalidation.
     *
     * An idle wake-up does not invalidate any templates; it only recalculates the next required tick.
     */
    private val IDLE = 1.minutes

    @Volatile
    private var task: Job? = null

    /**
     * Starts the scheduler task.
     */
    fun startTask() {
        task = TabPlatform.launch { run() }
    }

    /**
     * Cancels the current scheduler task, if one is running.
     */
    fun cancelTask() {
        task?.cancel()
        task = null
    }

    /**
     * Runs until cancelled. A failing pass is logged and retried after [RETRY_AFTER_FAILURE]
     * instead of ending the scheduler until the next restart.
     */
    private suspend fun run() {
        while (currentCoroutineContext().isActive) {
            try {
                val tick = nextTick(
                    TablistService.templates(),
                    ZonedDateTime.now(),
                    TablistService.refreshInterval()
                )

                delay(tick.delay)
                tick.reason?.let { TablistService.invalidateAll(it) }
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (throwable: Throwable) {
                log.atWarning()
                    .withCause(throwable)
                    .log("Tablist scheduler pass failed, trying again in %s", RETRY_AFTER_FAILURE)
                delay(RETRY_AFTER_FAILURE)
            }
        }
    }

    /**
     * Determines the earliest point at which [templates] may need to be rendered again without an
     * explicit external invalidation.
     *
     * Clock-based templates are scheduled for the beginning of the next minute, periodic
     * placeholders are scheduled according to the shortest [UpdateCondition.Every] interval among
     * all referenced placeholders, and per-player templates are refreshed after [fallbackInterval]
     * to account for values whose changes cannot be observed directly.
     *
     * When multiple conditions apply, the earliest one determines the returned tick. All periodic
     * placeholders are invalidated together at their shortest requested interval, so placeholders
     * with longer intervals may be evaluated more frequently than requested.
     *
     * If no periodic refresh is required, an idle tick is returned without an invalidation reason.
     *
     * @param templates the currently active tab list templates
     * @param now the current time used to calculate the next clock boundary
     * @param fallbackInterval the refresh interval for per-player templates with unobservable values;
     * raised to [MIN_FALLBACK_INTERVAL] if shorter
     * @return the next scheduler tick
     */
    fun nextTick(
        templates: TemplateDependencies,
        now: ZonedDateTime,
        fallbackInterval: Duration
    ): Tick {
        val ticks = ObjectArrayList<Tick>(3)

        if (templates.usesClock) {
            ticks += Tick(untilNextMinute(now), TablistUpdateReason.CLOCK)
        }

        val periodic = templates.placeholders.filter { it.interval() != null }
        periodic.minOfOrNull { it.interval()!! }?.let { shortest ->
            ticks += Tick(shortest, TablistUpdateReason.Placeholders(periodic.toSet()))
        }

        if (templates.rendersPerPlayer) {
            ticks += Tick(
                fallbackInterval.coerceAtLeast(MIN_FALLBACK_INTERVAL),
                TablistUpdateReason.UnknownPlaceholders
            )
        }

        return ticks.minByOrNull { it.delay } ?: Tick(IDLE, null)
    }

    /**
     * Returns the shortest periodic update interval configured for this placeholder.
     *
     * @return the shortest [UpdateCondition.Every] interval, or `null` if this placeholder has no
     * periodic update condition
     */
    private fun TabPlaceholder.interval(): Duration? {
        return UpdateCondition.flatten(updates)
            .filterIsInstance<UpdateCondition.Every>()
            .minOfOrNull { it.interval }
    }

    /**
     * Calculates the duration until shortly after the beginning of the next minute.
     *
     * @param now the current time
     * @return the duration until the next minute boundary plus [PAST_THE_MINUTE]
     */
    private fun untilNextMinute(now: ZonedDateTime): Duration {
        val nextMinute = now.truncatedTo(ChronoUnit.MINUTES).plusMinutes(1)
        return java.time.Duration.between(now, nextMinute).toKotlinDuration() + PAST_THE_MINUTE
    }
}
