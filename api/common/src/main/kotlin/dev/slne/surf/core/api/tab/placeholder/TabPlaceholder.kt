package dev.slne.surf.core.api.tab.placeholder

import net.kyori.adventure.text.Component

/**
 * Represents a value that can be referenced from tab list header and footer templates.
 *
 * Registered placeholders are known to the tab list: [updates] tells it when their value may have
 * changed, so it starts an update then instead of polling. An update reads every placeholder the
 * templates contain (see [UpdateCondition]), and a player is only sent the header and the footer
 * when the rendered result changed.
 *
 * This differs from unknown placeholders, whose changes cannot be observed directly and therefore
 * require periodic per-player rendering.
 */
public interface TabPlaceholder {

    /**
     * The tag name used to reference this placeholder from a template, without angle brackets.
     *
     * Tag names must be lowercase and unique among all registered placeholders. Names reserved by
     * built-in placeholders cannot be registered.
     */
    public val tagName: String

    /**
     * Defines when this placeholder's value may have changed and should be evaluated again.
     */
    public val updates: UpdateCondition

    /**
     * Resolves the current value of this placeholder.
     *
     * Called synchronously during every tab list update, not only when [updates] fires, so it has to
     * be cheap and must not block.
     *
     * @return the current placeholder value
     */
    public fun value(): Component
}

/**
 * Creates a [TabPlaceholder] backed by the supplied [value] provider.
 *
 * @param tagName the lowercase tag name used to reference the placeholder from templates
 * @param updates the condition describing when the placeholder value may change
 * @param value resolves the current placeholder value
 * @return a placeholder using the supplied configuration and value provider
 */
public fun tabPlaceholder(
    tagName: String,
    updates: UpdateCondition,
    value: () -> Component
): TabPlaceholder = object : TabPlaceholder {
    override val tagName = tagName
    override val updates = updates
    override fun value() = value()
    override fun toString() = "TabPlaceholder(<$tagName>, $updates)"
}
