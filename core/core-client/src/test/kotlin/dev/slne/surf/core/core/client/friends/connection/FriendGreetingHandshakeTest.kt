package dev.slne.surf.core.core.client.friends.connection

import java.util.*
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FriendGreetingHandshakeTest {
    private val uuid = UUID.randomUUID()

    @Test
    fun `greets once both the local join and the network join are recorded`() {
        assertFalse(FriendConnectionNotifier.recordGreeting(uuid, joinedHere = true))
        assertTrue(FriendConnectionNotifier.recordGreeting(uuid, joinedHere = false))
    }

    @Test
    fun `a server switch followed by a quit leaves nothing for a later network join`() {
        // Switched to this server: only the local join is recorded, then the player leaves.
        assertFalse(FriendConnectionNotifier.recordGreeting(uuid, joinedHere = true))
        FriendConnectionNotifier.onQuitThisServer(uuid)

        // The next network join is reported before the player is here: no greeting yet.
        assertFalse(FriendConnectionNotifier.recordGreeting(uuid, joinedHere = false))
        // Only the local join that follows completes it.
        assertTrue(FriendConnectionNotifier.recordGreeting(uuid, joinedHere = true))
    }
}
