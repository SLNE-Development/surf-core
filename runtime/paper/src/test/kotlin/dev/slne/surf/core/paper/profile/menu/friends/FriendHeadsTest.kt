package dev.slne.surf.core.paper.profile.menu.friends

import java.util.*
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FriendHeadsTest {

    @Test
    fun `player names are passed on to the profile`() {
        assertTrue(isPlayerName("Notch"))
        assertTrue(isPlayerName("a_name_with_16ch"))
    }

    @Test
    fun `the UUID the menu shows for an unknown name is not a player name`() {
        assertFalse(isPlayerName(UUID.randomUUID().toString()), "Paper rejects names over 16 characters")
        assertFalse(isPlayerName(""))
        assertFalse(isPlayerName("with space"))
    }
}
