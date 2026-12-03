package dev.slne.surf.core.core.client.chat.message

import java.util.*
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class JoinedPlayersTest {
    private val uuid = UUID.randomUUID()

    @Test
    fun `a player who joined has left once`() {
        val joinedPlayers = JoinedPlayers()

        joinedPlayers.joined(uuid)

        assertTrue(joinedPlayers.left(uuid))
        assertFalse(joinedPlayers.left(uuid))
    }

    @Test
    fun `a player who never joined has not left`() {
        val joinedPlayers = JoinedPlayers()

        assertFalse(joinedPlayers.left(uuid))
    }

    @Test
    fun `other players are tracked separately`() {
        val joinedPlayers = JoinedPlayers()
        val other = UUID.randomUUID()

        joinedPlayers.joined(uuid)

        assertFalse(joinedPlayers.left(other))
        assertTrue(joinedPlayers.left(uuid))
    }
}
