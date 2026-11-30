package dev.slne.surf.core.core.client.friends

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.api.friends.result.FriendRequestStateResult
import dev.slne.surf.core.core.client.i18n.TestTranslations
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class FriendRequestAnswerMessageTest {
    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    @Test
    fun `a successful answer is confirmed by the friends event, not here`() {
        assertNull(friendRequestAnswerFailureMessage(FriendRequestStateResult.Success, "de"))
    }

    @Test
    fun `answering a request that is gone tells the player, by click and by command alike`() {
        val gone = FriendRequestStateResult.NoFriendRequest(UUID.randomUUID())

        assertEquals(
            "» | Du hast keine Freundschaftsanfrage von diesem Spieler erhalten.",
            friendRequestAnswerFailureMessage(gone, "de")?.plain(),
        )
        assertEquals(
            "» | You have not received a friend request from this player.",
            friendRequestAnswerFailureMessage(gone, "en")?.plain(),
        )
    }
}
