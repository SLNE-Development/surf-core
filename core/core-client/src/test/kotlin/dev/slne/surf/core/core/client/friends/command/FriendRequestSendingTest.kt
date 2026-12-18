package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.api.friends.result.FriendRequestCreateResult
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.friends.friendRequestsDisabledMessage
import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.client.util.undeliverableMessage
import java.util.*
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class FriendRequestSendingTest {
    private val target = SurfPlayer(UUID.randomUUID())
    private val targetName = "Keviro"

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    @Test
    fun `a target who never joined the network is reported as not found`() {
        val sender = UUID.randomUUID()

        val message = runBlocking { sendFriendRequest(sender, target, "de", hasJoined = { false }) }

        assertEquals(runBlocking { sendFriendRequest(sender, null, "de") }, message)
        assertEquals("» | Der angegebene Spieler wurde nicht gefunden.", message?.plain())
    }

    @Test
    fun `a request blocked by an ignore reads like disabled requests`() {
        for (language in listOf("de", "en")) {
            val blocked = failureMessage(FriendRequestCreateResult.Blocked(target.uuid), targetName, language)

            assertEquals(friendRequestsDisabledMessage(targetName, language), blocked)
            assertEquals(
                failureMessage(FriendRequestCreateResult.RequestsDisabled(target.uuid), targetName, language),
                blocked
            )
        }
    }

    @Test
    fun `a blocked request does not use the undeliverable message of direct messages`() {
        assertNotEquals(
            undeliverableMessage(),
            failureMessage(FriendRequestCreateResult.Blocked(target.uuid), targetName, "de")
        )
    }

    @Test
    fun `the cooldown names the remaining time in the player's language`() {
        val result = FriendRequestCreateResult.OnCooldown(target.uuid, 90.minutes)

        assertEquals(
            "» | Du kannst Keviro erst in 1 Stunde : 30 Minuten wieder eine Freundschaftsanfrage senden.",
            failureMessage(result, targetName, "de")?.plain()
        )
        assertEquals(
            "» | You can send Keviro another friend request in 1 hour : 30 minutes.",
            failureMessage(result, targetName, "en")?.plain()
        )
    }
}
