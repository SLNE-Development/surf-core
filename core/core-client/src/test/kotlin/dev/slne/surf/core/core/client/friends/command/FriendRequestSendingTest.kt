package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.api.friends.result.FriendRequestCreateResult
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.friendRequestsDisabledMessage
import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.client.util.undeliverableMessage
import java.util.*
import kotlin.time.Duration.Companion.minutes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class FriendRequestSendingTest {
    private val target = SurfPlayer(
        uuid = UUID.randomUUID(),
        lastKnownName = "Keviro",
        firstSeen = null,
        lastSeen = null,
        transferred = false,
    )

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    @Test
    fun `a request blocked by an ignore reads like disabled requests`() {
        for (language in listOf("de", "en")) {
            val blocked = failureMessage(FriendRequestCreateResult.Blocked(target.uuid), target, language)

            assertEquals(friendRequestsDisabledMessage(target, language), blocked)
            assertEquals(failureMessage(FriendRequestCreateResult.RequestsDisabled(target.uuid), target, language), blocked)
        }
    }

    @Test
    fun `a blocked request does not use the undeliverable message of direct messages`() {
        assertNotEquals(undeliverableMessage(), failureMessage(FriendRequestCreateResult.Blocked(target.uuid), target, "de"))
    }

    @Test
    fun `the cooldown names the remaining time in the player's language`() {
        val result = FriendRequestCreateResult.OnCooldown(target.uuid, 90.minutes)

        assertEquals(
            "» | Du kannst Keviro erst in 1 Stunde : 30 Minuten wieder eine Freundschaftsanfrage senden.",
            failureMessage(result, target, "de")?.plain()
        )
        assertEquals(
            "» | You can send Keviro another friend request in 1 hour : 30 minutes.",
            failureMessage(result, target, "en")?.plain()
        )
    }
}
