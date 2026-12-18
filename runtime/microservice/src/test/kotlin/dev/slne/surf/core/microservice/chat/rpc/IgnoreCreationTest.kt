package dev.slne.surf.core.microservice.chat.rpc

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class IgnoreCreationTest {
    private val steps = mutableListOf<String>()

    private fun create(targetHasJoined: Boolean = true, stored: Boolean = true) = runBlocking {
        IgnoreCreation.create(
            targetHasJoined = { targetHasJoined },
            storeIgnore = { steps += "store"; stored },
            deleteFriendRequests = { steps += "delete requests" },
        )
    }

    @Test
    fun `a target who never joined is refused and nothing is written`() {
        assertFalse(create(targetHasJoined = false))
        assertEquals(emptyList<String>(), steps)
    }

    @Test
    fun `a new ignore also deletes the friend requests between both`() {
        assertTrue(create())
        assertEquals(listOf("store", "delete requests"), steps)
    }

    @Test
    fun `an existing ignore changes nothing`() {
        assertFalse(create(stored = false))
        assertEquals(listOf("store"), steps)
    }
}
