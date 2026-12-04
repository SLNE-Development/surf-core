package dev.slne.surf.core.paper.vanish.listener

import com.destroystokyo.paper.event.server.AsyncTabCompleteEvent
import dev.slne.surf.core.paper.vanish.util.maySee
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

/**
 * Removes the names of players the sender may not see (the network vanish rule) from the
 * suggestions of commands of other plugins; surf-core's own arguments decide themselves. A player
 * who is not vanished is never removed.
 */
object TabCompleteListener : Listener {
    @EventHandler
    fun onTabComplete(event: AsyncTabCompleteEvent) {
        val player = event.sender as? Player ?: return
        val completions = event.completions

        val iterator = completions.iterator()

        while (iterator.hasNext()) {
            val suggestion = iterator.next()

            val target = Bukkit.getPlayerExact(suggestion) ?: continue

            if (!player.maySee(target.uniqueId)) {
                iterator.remove()
            }
        }
    }
}