package dev.slne.surf.core.core.client.tab.hook

import dev.slne.surf.core.api.settings.setting.FriendHighlightStyle
import dev.slne.surf.core.core.client.friends.FriendsClient
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** The tab list runs on servers where the friends feature is switched off. */
class FriendsHookWithoutFriendsTest {
    @Test
    fun `nobody is highlighted when the friends lists are not loaded`() {
        assertFalse(FriendsClient.isLoaded)
        assertEquals(FriendHighlightStyle.NONE, FriendsHook.highlightStyle(UUID.randomUUID(), UUID.randomUUID()))
    }

    @Test
    fun `reading friends without the lists fails with a clear message`() {
        val error = assertThrows<IllegalStateException> { FriendsClient.friendshipsOf(UUID.randomUUID()) }
        assert("not loaded" in error.message.orEmpty())
    }
}
