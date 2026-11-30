package dev.slne.surf.core.core.client.queue.command

import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.client.queue.metrics.PerQueueMetrics
import dev.slne.surf.core.core.client.queue.metrics.QueueMetricsSnapshot
import dev.slne.surf.core.core.client.queue.queue.QueueFixResult
import dev.slne.surf.core.core.common.queue.queue.RedisQueueLockResetResult
import dev.slne.surf.core.i18n.Languages
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class QueueMessagesTest {

    @BeforeEach
    fun loadTranslations() = TestTranslations.load()

    private fun Component.plain() = PlainTextComponentSerializer.plainText().serialize(this)

    @Test
    fun `pause status reads the same in German and is translated to English`() {
        val german = QueueMessages.queuePauseStatus(Languages.DE, "survival", true).plain()
        val english = QueueMessages.queuePauseStatus(Languages.EN, "survival", false).plain()

        assertEquals(true, german.endsWith("Die Warteschlange survival ist pausiert."), german)
        assertEquals(true, english.endsWith("The queue survival is running."), english)
    }

    @Test
    fun `enqueue mentions the priority only when one was given`() {
        val withPriority = QueueMessages.playerEnqueued(Languages.DE, "Ammo", "survival", 5).plain()
        val without = QueueMessages.playerEnqueued(Languages.EN, "Ammo", "survival", null).plain()

        assertEquals(true, withPriority.endsWith("Ammo wurde in die Warteschlange survival eingereiht (Priorität 5)."), withPriority)
        assertEquals(true, without.endsWith("Ammo was added to the queue survival."), without)
    }

    @Test
    fun `fix result translates yes and no`() {
        val result = QueueFixResult(
            sizeBefore = 3,
            sizeAfter = 1,
            wasPaused = true,
            lockReset = RedisQueueLockResetResult(
                transferDeleted = true,
                cleanupDeleted = false,
                transferInitialized = true,
                cleanupInitialized = false
            )
        )

        val german = QueueMessages.queueFixed(Languages.DE, "survival", result).plain()
        val english = QueueMessages.queueFixed(Languages.EN, "survival", result).plain()

        assertEquals(5, german.lines().size, german)
        assertEquals(true, german.contains("War pausiert: ja (läuft wieder)"), german)
        assertEquals(true, german.contains("Einträge: 3 → 1 (2 entfernt)"), german)
        assertEquals(true, english.contains("Was paused: yes (running again)"), english)
        assertEquals(true, english.contains("Transfer semaphore: deleted=true, recreated=true"), english)
    }

    @Test
    fun `metrics snapshot has one line per queue after the totals`() {
        val snapshot = QueueMetricsSnapshot(
            totalTransfers = 3,
            totalEnqueues = 4,
            totalDequeues = 1,
            totalFailedTransfers = 1,
            totalGraceExpiries = 0,
            totalRetryExhausted = 0,
            totalLockAttempts = 2,
            totalLockAcquired = 2,
            totalCleanupCycles = 5,
            totalCleanupRemovals = 1,
            totalTicks = 100,
            perQueue = mapOf("survival" to PerQueueMetrics(transfers = 1, enqueues = 1, dequeues = 0, failedTransfers = 0, skips = 0))
        )

        val lines = QueueMessages.metricsSnapshot(Languages.EN, snapshot, mapOf("survival" to 2, "event" to 0))
            .map { it.plain() }

        assertEquals(10, lines.size, lines.joinToString("\n"))
        assertEquals(true, lines.last().endsWith("event: size=0, transfers=0, failed=0, skipped=0"), lines.last())
    }
}
