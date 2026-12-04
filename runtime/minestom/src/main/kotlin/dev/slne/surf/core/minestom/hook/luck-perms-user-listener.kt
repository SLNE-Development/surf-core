package dev.slne.surf.core.minestom.hook

import dev.slne.surf.api.core.luckperms.LuckPermsAccess
import net.luckperms.api.event.node.NodeAddEvent
import net.luckperms.api.event.node.NodeRemoveEvent
import net.luckperms.api.event.user.UserDataRecalculateEvent
import net.luckperms.api.model.user.User

/**
 * Calls [onChange] whenever the LuckPerms data (nodes, prefix, groups, ...) of a user changes.
 *
 * Minestom has no plugin object LuckPerms could tie the subscriptions to (Paper passes the plugin
 * as owner), so the caller closes the returned handle in its `onDisable`.
 */
fun subscribeToLuckPermsUserChanges(onChange: (User) -> Unit): AutoCloseable {
    val eventBus = LuckPermsAccess.luckperms.eventBus

    val subscriptions = listOf(
        eventBus.subscribe(NodeAddEvent::class.java) { event ->
            (event.target as? User)?.let(onChange)
        },
        eventBus.subscribe(NodeRemoveEvent::class.java) { event ->
            (event.target as? User)?.let(onChange)
        },
        eventBus.subscribe(UserDataRecalculateEvent::class.java) { event ->
            onChange(event.user)
        },
    )
    return AutoCloseable { subscriptions.forEach { it.close() } }
}
