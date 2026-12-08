package dev.slne.surf.core.api.tab

import dev.slne.surf.core.api.feature.requiredFeatureService
import dev.slne.surf.core.api.tab.placeholder.TabPlaceholder
import java.util.*

private val instance = requiredFeatureService<SurfTabApi>("tab")

public interface SurfTabApi {

    /**
     * Registers the specified [placeholder].
     *
     * Templates referencing the placeholder are re-rendered for all players when it is registered.
     * Subsequent updates are controlled by the placeholder's [TabPlaceholder.updates] condition.
     *
     * @param placeholder the placeholder to register
     * @throws IllegalArgumentException if the placeholder name is already registered or is not
     * lowercase
     */
    public fun registerPlaceholder(placeholder: TabPlaceholder)

    /**
     * Unregisters the specified [placeholder].
     *
     * @param placeholder the placeholder to unregister
     */
    public fun unregisterPlaceholder(placeholder: TabPlaceholder)

    /**
     * Invalidates the specified [placeholders], indicating that their values may have changed.
     *
     * Templates referencing at least one of the placeholders are re-rendered. Updated content is sent
     * only when the rendered result differs from the previous result.
     *
     * For placeholders using
     * [dev.slne.surf.core.api.tab.placeholder.UpdateCondition.OnDemand], invalidation is the only update
     * trigger. For all other update conditions, it acts as an additional trigger.
     *
     * @param placeholders the placeholders to invalidate
     */
    public fun invalidate(vararg placeholders: TabPlaceholder)

    /**
     * Re-renders the tab entry of the player identified by [playerUuid].
     *
     * The updated entry is sent only if its visible content has changed. Plugins that modify their
     * contribution in [dev.slne.surf.core.api.tab.event.TabEntryRenderEvent] should call this method after
     * the relevant data changes.
     *
     * @param playerUuid the UUID of the player whose tab entry should be updated
     */
    public fun updateTabEntry(playerUuid: UUID)

    /**
     * Requests an [updateTabEntry] for the player identified by [playerUuid] on every server in the
     * network.
     *
     * The update request is propagated through the tab list's internal communication channel.
     *
     * @param playerUuid the UUID of the player whose tab entry should be updated
     */
    public fun broadcastTabEntryUpdate(playerUuid: UUID)

    public companion object : SurfTabApi by instance {
        public val INSTANCE: SurfTabApi get() = instance
    }
}
