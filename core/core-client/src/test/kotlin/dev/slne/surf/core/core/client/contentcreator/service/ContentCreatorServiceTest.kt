package dev.slne.surf.core.core.client.contentcreator.service

import dev.slne.surf.core.api.connection.impl.TwitchConnection
import dev.slne.surf.core.api.contentcreator.listener.StateChangeListener
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.api.contentcreator.platform.PlatformType
import java.util.*
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ContentCreatorServiceTest {
    private val player = UUID.randomUUID()

    @AfterEach
    fun tearDown() {
        ContentCreatorService.endSession(player)
    }

    @Test
    fun `a creator is found by the user id of the linked account`() {
        ContentCreatorService.beginSession(player)
        // a name that is no valid login (localized display name or the id as a fallback)
        ContentCreatorService.cacheCreator(player, TwitchConnection(twitchName = "123456", twitchId = 123456))

        val creator = ContentCreatorService.findByTwitchId("123456")
        assertEquals("123456", creator?.twitchId)
        assertSame(ContentCreatorService.getContentCreator(player), creator)
        assertNull(ContentCreatorService.findByTwitchId("999"))
    }

    @Test
    fun `an unregistered state change listener is no longer called`() {
        ContentCreatorService.beginSession(player)
        ContentCreatorService.cacheCreator(player, TwitchConnection(twitchName = "somestreamer", twitchId = 42))

        var calls = 0
        val listener = StateChangeListener { _, _, _ -> calls++ }
        ContentCreatorService.registerStateChangeListener(listener)

        ContentCreatorService.updatePlatformState(player, PlatformType.TWITCH, PlatformState.ONLINE)
        assertTrue(ContentCreatorService.unregisterStateChangeListener(listener))
        ContentCreatorService.updatePlatformState(player, PlatformType.TWITCH, PlatformState.OFFLINE)

        assertEquals(1, calls)
        assertFalse(ContentCreatorService.unregisterStateChangeListener(listener))
    }
}
