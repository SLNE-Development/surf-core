package dev.slne.surf.core.minestom.essentials.util

import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class SpeedConversionTest {
    @Test
    fun `speed is half of the bukkit value and clamped`() {
        assertEquals(0.1f, speedToMinestom(2.0), 1e-6f)
        assertEquals(0.05f, speedToMinestom(1.0), 1e-6f)
        assertEquals(0.5f, speedToMinestom(15.0), 1e-6f)
        assertEquals(0f, speedToMinestom(-1.0), 1e-6f)
    }
}
