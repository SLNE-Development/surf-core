package dev.slne.surf.core.api.tab.placeholder

import dev.slne.surf.api.core.event.SurfEvent
import kotlin.time.Duration

/**
 * Defines when the value of a [TabPlaceholder] may have changed.
 *
 * An update condition decides when the tab list *starts* an update of the header and the footer.
 * It does not limit how often the placeholder itself is evaluated: every update reads the current
 * value of every placeholder the templates contain, so a placeholder is also evaluated when a
 * player joins or leaves, every minute while a template shows the clock, on the interval of another
 * placeholder and after a configuration change, whatever its own condition says. The header and the
 * footer are only sent to a player when the rendered result actually changed.
 *
 * [TabPlaceholder.value] must therefore be cheap; cache an expensive value yourself and refresh the
 * cache when it changes.
 *
 * Multiple conditions can be combined using [plus].
 */
public sealed interface UpdateCondition {

    /**
     * Indicates that the placeholder value never changes. No update is started for it; it is still
     * read whenever an update starts for another reason.
     */
    public data object Never : UpdateCondition

    /**
     * Indicates that the placeholder value changes only when explicitly invalidated through
     * [dev.slne.surf.core.api.tab.SurfTabApi.invalidate]. Only an invalidation starts an update for
     * it; it is still read whenever an update starts for another reason.
     */
    public data object OnDemand : UpdateCondition

    /**
     * Starts an update after each [interval].
     *
     * All periodic placeholders are refreshed together on the shortest interval among them, so a
     * placeholder with a longer interval can be evaluated more often than it asks for.
     *
     * @property interval the interval between evaluations
     * @throws IllegalArgumentException if [interval] is not positive
     */
    public data class Every(val interval: Duration) : UpdateCondition {
        init {
            require(interval.isPositive()) { "interval must be positive but was $interval" }
        }
    }

    /**
     * Re-evaluates the placeholder when an event assignable to [type] is dispatched on the Surf
     * event bus and satisfies [matches].
     *
     * @param E the event type observed by this condition
     * @property type the event class to observe
     * @property matches determines whether a received event should trigger an update
     */
    public class OnEvent<E : SurfEvent>(
        public val type: Class<E>,
        public val matches: (E) -> Boolean = { true }
    ) : UpdateCondition {
        override fun toString(): String = "OnEvent(${type.simpleName})"
    }

    /**
     * Combines multiple update [conditions].
     *
     * The placeholder is considered invalid whenever any contained condition is triggered.
     *
     * @property conditions the conditions that can trigger an update
     */
    public data class AnyOf(val conditions: List<UpdateCondition>) : UpdateCondition

    /**
     * Combines this condition with [other].
     *
     * Nested [AnyOf] conditions are flattened in the resulting condition.
     *
     * @param other the condition to combine with this one
     * @return a condition triggered whenever either condition is triggered
     */
    public operator fun plus(other: UpdateCondition): UpdateCondition = AnyOf(flatten(this) + flatten(other))

    public companion object {

        /**
         * Creates an [OnEvent] condition for events of type [E].
         *
         * @param E the event type to observe
         * @param matches determines whether a received event should trigger an update
         * @return an event-based update condition
         */
        public inline fun <reified E : SurfEvent> onEvent(
            noinline matches: (E) -> Boolean = { true }
        ): OnEvent<E> = OnEvent(E::class.java, matches)

        /**
         * Returns all leaf conditions contained in [condition].
         *
         * Nested [AnyOf] instances are recursively unwrapped while all other condition types are
         * returned unchanged.
         *
         * @param condition the condition to flatten
         * @return the flattened leaf conditions
         */
        public fun flatten(condition: UpdateCondition): List<UpdateCondition> = when (condition) {
            is AnyOf -> condition.conditions.flatMap(::flatten)
            else -> listOf(condition)
        }
    }
}
