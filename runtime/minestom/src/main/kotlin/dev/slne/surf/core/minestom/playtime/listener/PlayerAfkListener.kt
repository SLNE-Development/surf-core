package dev.slne.surf.core.minestom.playtime.listener

import dev.slne.surf.api.minestom.chat.AsyncPlayerChatEvent
import dev.slne.surf.api.minestom.event.EventRegistrar
import dev.slne.surf.api.minestom.extension.addListener
import dev.slne.surf.core.core.client.playtime.afk.AfkTracker
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.inventory.InventoryPreClickEvent
import net.minestom.server.event.player.PlayerBlockInteractEvent
import net.minestom.server.event.player.PlayerChatEvent
import net.minestom.server.event.player.PlayerCommandEvent
import net.minestom.server.event.player.PlayerMoveEvent
import net.minestom.server.event.player.PlayerUseItemEvent

/**
 * Records the activity of players for the afk detection: looking around, chatting, running
 * commands, clicking in inventories (menus) and using blocks or items.
 */
object PlayerAfkListener : EventRegistrar {
    override fun register(node: EventNode<Event>) {
        node.addListener<PlayerMoveEvent> { event ->
            val position = event.player.position
            val newPosition = event.newPosition

            if (newPosition.yaw == position.yaw && newPosition.pitch == position.pitch) {
                return@addListener
            }

            AfkTracker.recordActivity(event.player.uuid)
        }
        // surf-api's signed chat handles the chat packets itself and fires its own event; the
        // vanilla one is kept for servers without it.
        AsyncPlayerChatEvent.addListener { AfkTracker.recordActivity(it.player.uuid) }
        node.addListener<PlayerChatEvent> { AfkTracker.recordActivity(it.player.uuid) }
        node.addListener<PlayerCommandEvent> { AfkTracker.recordActivity(it.player.uuid) }
        node.addListener<InventoryPreClickEvent> { AfkTracker.recordActivity(it.player.uuid) }
        node.addListener<PlayerBlockInteractEvent> { AfkTracker.recordActivity(it.player.uuid) }
        node.addListener<PlayerUseItemEvent> { AfkTracker.recordActivity(it.player.uuid) }
    }
}
