package dev.slne.surf.core.core.client.player

import java.time.OffsetDateTime
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LastSeenAnswerTest {
    private val now = OffsetDateTime.parse("2026-12-04T15:00:00+01:00")
    private val joined = OffsetDateTime.parse("2026-12-04T09:30:00+01:00")

    private fun answer(online: Boolean, visible: Boolean, stored: OffsetDateTime? = joined) = runBlocking {
        lastSeenAnswer(online, visible, now = { now }) { stored }
    }

    @Test
    fun `an online player the viewer may see was last seen now`() {
        assertEquals(now, answer(online = true, visible = true))
    }

    @Test
    fun `a hidden online player is answered with the stored time, like an offline one`() {
        assertEquals(joined, answer(online = true, visible = false), "now would reveal the vanished player")
    }

    @Test
    fun `an offline player is answered with the stored time`() {
        assertEquals(joined, answer(online = false, visible = true))
        assertNull(answer(online = false, visible = true, stored = null))
    }
}
