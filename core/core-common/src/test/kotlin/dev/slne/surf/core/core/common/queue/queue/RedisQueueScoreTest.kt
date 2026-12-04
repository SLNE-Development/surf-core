package dev.slne.surf.core.core.common.queue.queue

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class RedisQueueScoreTest {

    @Test
    fun `fields survive packing at their limits`() {
        for (priority in listOf(0, 1, RedisQueueScore.MAX_PRIORITY)) {
            for (delta in listOf(0L, 1L, RedisQueueScore.MAX_DELTA_MS)) {
                for (sequence in listOf(0, 1, RedisQueueScore.MAX_SEQUENCE)) {
                    val score = RedisQueueScore.pack(priority, delta, sequence)

                    assertEquals(priority, score.priority)
                    assertEquals(delta, score.deltaMs)
                    assertEquals(sequence, score.sequence)
                }
            }
        }
    }

    @Test
    fun `the largest score is exactly representable`() {
        val max = RedisQueueScore.pack(0, RedisQueueScore.MAX_DELTA_MS, RedisQueueScore.MAX_SEQUENCE)

        assertEquals(RedisQueueScore.MAX_PACKED.toDouble(), max.packed)
        assertEquals(RedisQueueScore.MAX_PACKED, max.packed.toLong())
    }

    @Test
    fun `higher priority sorts before an earlier time`() {
        val premiumLate = RedisQueueScore.pack(10, 5_000, 0)
        val normalEarly = RedisQueueScore.pack(0, 0, 0)

        assertTrue(premiumLate.packed < normalEarly.packed)
    }

    @Test
    fun `earlier time sorts before a smaller sequence`() {
        assertTrue(RedisQueueScore.pack(0, 1, RedisQueueScore.MAX_SEQUENCE).packed < RedisQueueScore.pack(0, 2, 0).packed)
        assertTrue(RedisQueueScore.pack(0, 1, 0).packed < RedisQueueScore.pack(0, 1, 1).packed)
    }

    @Test
    fun `next after carries over the sequence into the time`() {
        val next = RedisQueueScore.pack(3, 7, RedisQueueScore.MAX_SEQUENCE).nextAfter()!!

        assertEquals(3, next.priority)
        assertEquals(8, next.deltaMs)
        assertEquals(0, next.sequence)
    }

    @Test
    fun `next after the largest score does not exist`() {
        assertNull(RedisQueueScore(RedisQueueScore.MAX_PACKED.toDouble()).nextAfter())
    }

    @Test
    fun `out of range fields are rejected`() {
        assertThrows<IllegalArgumentException> { RedisQueueScore.pack(RedisQueueScore.MAX_PRIORITY + 1, 0, 0) }
        assertThrows<IllegalArgumentException> { RedisQueueScore.pack(0, RedisQueueScore.MAX_DELTA_MS + 1, 0) }
        assertThrows<IllegalArgumentException> { RedisQueueScore.pack(0, 0, RedisQueueScore.MAX_SEQUENCE + 1) }
        assertThrows<IllegalArgumentException> { RedisQueueScore.pack(-1, 0, 0) }
    }
}
