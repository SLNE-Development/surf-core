package dev.slne.surf.core.launcher.server

import dev.slne.surf.core.launcher.api.LauncherConstants
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LauncherConstantsTest {
    @Test
    fun `only the environment marker of the current launcher means it announces online`() {
        assertTrue(LauncherConstants.announcesOnline("true"))
        assertFalse(LauncherConstants.announcesOnline(null))
        assertFalse(LauncherConstants.announcesOnline(" "))
    }
}
