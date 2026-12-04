package dev.slne.surf.core.microservice.friends.rpc

import dev.slne.surf.core.api.friends.model.Friendship
import dev.slne.surf.core.core.common.friends.rpc.FriendRequestAnswer
import dev.slne.surf.core.core.common.friends.rpc.FriendRequestState
import java.time.OffsetDateTime
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FriendRequestAnsweringTest {
    private val sender = UUID.randomUUID()
    private val target = UUID.randomUUID()
    private val friendships = listOf(
        Friendship(sender, target, OffsetDateTime.now()),
        Friendship(target, sender, OffsetDateTime.now()),
    )

    private val calls = mutableListOf<String>()

    private fun answer(state: FriendRequestState, requestPending: Boolean) = runBlocking {
        FriendRequestAnswering.answer(
            state,
            deleteRequest = { calls += "delete"; requestPending },
            deleteCounterRequest = { calls += "delete-counter" },
            createFriendship = { calls += "create"; friendships },
            recordDeclineCooldown = { calls += "cooldown" },
        )
    }

    @Test
    fun `accepting a pending request creates the friendship and removes a counter request`() {
        assertEquals(FriendRequestAnswer.Accepted(friendships), answer(FriendRequestState.ACCEPT, requestPending = true))
        assertEquals(listOf("delete", "delete-counter", "create"), calls)
    }

    @Test
    fun `accepting a request that is gone changes nothing`() {
        // Withdrawn at the same moment, or the second click of a double accept.
        assertEquals(FriendRequestAnswer.NotFound, answer(FriendRequestState.ACCEPT, requestPending = false))
        assertEquals(listOf("delete"), calls)
    }

    @Test
    fun `declining a pending request starts the cooldown`() {
        assertEquals(FriendRequestAnswer.Declined, answer(FriendRequestState.DECLINE, requestPending = true))
        assertEquals(listOf("delete", "cooldown"), calls)
    }

    @Test
    fun `declining a request that is gone starts no cooldown`() {
        assertEquals(FriendRequestAnswer.NotFound, answer(FriendRequestState.DECLINE, requestPending = false))
        assertEquals(listOf("delete"), calls)
    }
}
