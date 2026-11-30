package dev.slne.surf.core.velocity.queue.queue

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.velocity.queue.util.toVelocityPlayer
import it.unimi.dsi.fastutil.objects.ObjectList
import java.util.*
import net.kyori.adventure.text.Component

class QueueDisplay(private val queue: VelocityQueueImpl) {

    private val renderer = QueueActionBarRenderer(queue.serverName)

    private var cachedUuidsWithPosition: ObjectList<UUID>? = null

    suspend fun tick() {
        if (queue.tickCount % 3L == 0L) {
            cachedUuidsWithPosition = queue.getAllUuidsOrderedByPosition()
        }

        updateActionBars()
    }

    private suspend fun updateActionBars() {
        val uuidsWithPosition = cachedUuidsWithPosition ?: return
        val total = uuidsWithPosition.size
        if (total == 0) return

        if (queue.isPaused()) {
            // Rendered once per language and tick, every receiver sees it in their own language.
            val messages = HashMap<String, Component>(2)
            for (index in 0 until total) {
                val uuid = uuidsWithPosition[index]
                val player = uuid.toVelocityPlayer() ?: continue
                val language = SurfTranslations.language(uuid)
                player.sendActionBar(messages.getOrPut(language) { renderer.paused(language) })
            }
            return
        }

        val frame = (queue.tickCount % QueueActionBarRenderer.FRAME_COUNT).toInt()
        val totalSuffix = "/$total"

        for (index in 0 until total) {
            val player = uuidsWithPosition[index].toVelocityPlayer() ?: continue

            player.sendActionBar(renderer.running(frame, "${index + 1}$totalSuffix"))
        }
    }
}
