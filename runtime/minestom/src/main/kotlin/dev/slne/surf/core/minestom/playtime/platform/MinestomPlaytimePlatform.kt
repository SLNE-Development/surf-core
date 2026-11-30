package dev.slne.surf.core.minestom.playtime.platform

import com.google.auto.service.AutoService
import dev.slne.surf.api.minestom.coroutine.minestomAsyncScope
import dev.slne.surf.api.minestom.extension.ConnectionManager
import dev.slne.surf.core.api.playtime.event.AfkStateChangeEvent
import dev.slne.surf.core.core.client.playtime.platform.PlaytimePlatform
import java.util.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@AutoService(PlaytimePlatform::class)
class MinestomPlaytimePlatform : PlaytimePlatform {
    /** Whether the surf-transaction API is on the classpath of this server. */
    override val transactionAvailable by lazy {
        runCatching { Class.forName("dev.slne.surf.transaction.api.user.TransactionUser") }.isSuccess
    }

    override fun onlinePlayer(playerUuid: UUID) = ConnectionManager.getOnlinePlayerByUuid(playerUuid)

    override fun launchAsync(block: suspend CoroutineScope.() -> Unit) =
        minestomAsyncScope.launch(block = block)

    /**
     * Runs [block] on the player's scheduler, which executes it during the player's next tick on
     * the thread that owns them.
     */
    override fun runForPlayer(playerUuid: UUID, block: () -> Unit) {
        val player = ConnectionManager.getOnlinePlayerByUuid(playerUuid) ?: return
        player.scheduler().scheduleNextTick {
            if (player.isOnline) {
                block()
            }
        }
    }

    /** Minestom's event dispatching is thread-safe; fired directly, as the original did. */
    override fun callAfkStateChangeEvent(event: AfkStateChangeEvent) {
        event.call()
    }
}
