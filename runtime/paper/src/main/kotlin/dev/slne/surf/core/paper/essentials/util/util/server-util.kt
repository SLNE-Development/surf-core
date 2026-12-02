package dev.slne.surf.core.paper.essentials.util.util

import dev.slne.surf.core.core.client.i18n.sendTranslated
import org.bukkit.Bukkit
import org.bukkit.Server

fun Server.isFolia() =
    runCatching { Class.forName("io.papermc.paper.threadedregions.RegionizedServer") }.isSuccess

/**
 * Sends [key] to every online player (only those with [permission] when given) and the console,
 * like `Bukkit.broadcast`, but rendered in the language of each receiver.
 */
fun broadcastTranslated(key: String, vararg placeholders: Pair<String, Any?>, permission: String? = null) {
    for (player in Bukkit.getOnlinePlayers()) {
        if (permission == null || player.hasPermission(permission)) {
            player.sendTranslated(key, *placeholders)
        }
    }
    Bukkit.getConsoleSender().sendTranslated(key, *placeholders)
}
