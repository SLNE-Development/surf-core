package dev.slne.surf.core.paper.join

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.join.BackendJoinChecks
import io.papermc.paper.event.player.PlayerServerFullCheckEvent
import kotlinx.coroutines.runBlocking
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.AsyncPlayerPreLoginEvent

object PaperJoinListener : Listener {
    /**
     * Checks players the proxy did not check for this server (see [BackendJoinChecks.checkArrival]).
     * Runs on Paper's async login thread, so waiting for LuckPerms or the microservice is fine here.
     */
    @EventHandler(priority = EventPriority.LOW)
    fun onAsyncPreLogin(event: AsyncPlayerPreLoginEvent) {
        if (event.loginResult != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return
        }

        val language = SurfTranslations.language(event.uniqueId)
        val denial = runBlocking { BackendJoinChecks.checkArrivalBounded(event.uniqueId, event.name, language) } ?: return
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, denial.reason)
    }

    /** The `max-players` join gate owns the player limit, so vanilla's full check always passes. */
    @Suppress("UnstableApiUsage")
    @EventHandler
    fun onServerFullCheck(event: PlayerServerFullCheckEvent) {
        event.allow(true)
    }
}
