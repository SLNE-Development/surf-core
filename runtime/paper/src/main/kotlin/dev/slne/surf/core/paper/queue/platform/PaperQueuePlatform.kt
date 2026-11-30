package dev.slne.surf.core.paper.queue.platform

import com.github.shynixn.mccoroutine.folia.launch
import com.google.auto.service.AutoService
import dev.slne.surf.core.core.client.queue.platform.QueuePlatform
import dev.slne.surf.core.core.client.queue.platform.TransferKickReason
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.queue.listener.PlayerKickedDueToFullServerListener
import java.util.*
import kotlinx.coroutines.CoroutineScope
import org.bukkit.Bukkit

@AutoService(QueuePlatform::class)
class PaperQueuePlatform : QueuePlatform {
    override fun maxPlayers() = Bukkit.getMaxPlayers()

    override fun onlinePlayerCount() = Bukkit.getOnlinePlayers().size

    override fun consumeKickReason(uuid: UUID) =
        PlayerKickedDueToFullServerListener.consumeKickReason(uuid)

    override fun launchAsync(block: suspend CoroutineScope.() -> Unit) = plugin.launch(block = block)
}
