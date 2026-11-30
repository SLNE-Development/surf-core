package dev.slne.surf.core.core.client.friends.util

import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TimeUtilsTest {

    @Test
    fun `rounds a started minute up`() {
        assertEquals(23.minutes, (22.minutes + 1.seconds).roundUpToMinutes())
    }

    @Test
    fun `keeps whole minutes`() {
        assertEquals(2.hours, 2.hours.roundUpToMinutes())
    }

    @Test
    fun `rounds less than a minute up to one minute`() {
        assertEquals(1.minutes, 5.seconds.roundUpToMinutes())
    }
}
