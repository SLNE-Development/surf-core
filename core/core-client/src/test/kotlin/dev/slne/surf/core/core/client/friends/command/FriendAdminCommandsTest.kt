package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.notice
import dev.slne.surf.core.core.client.i18n.TestTranslations
import java.util.*
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class FriendAdminCommandsTest {

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    @Test
    fun `nothing deleted is a neutral notice naming the player and target`() {
        assertEquals(
            notice("NotAmmo hat keine Freundschaftsanfrage-Cooldowns."),
            FriendAdminCommands.cooldownsCleared(0, "NotAmmo", null, "de")
        )
        assertEquals(
            notice("NotAmmo hat keine Freundschaftsanfrage-Cooldowns gegenüber FPNS."),
            FriendAdminCommands.cooldownsCleared(0, "NotAmmo", "FPNS", "de")
        )
        assertEquals(
            notice("NotAmmo has no friend request cooldowns towards FPNS."),
            FriendAdminCommands.cooldownsCleared(0, "NotAmmo", "FPNS", "en")
        )
    }

    @Test
    fun `deleted cooldowns are counted`() {
        val one = FriendAdminCommands.cooldownsCleared(1, "NotAmmo", "FPNS", "de") as CommandOutcome.Reply
        val many = FriendAdminCommands.cooldownsCleared(3, "NotAmmo", null, "de") as CommandOutcome.Reply
        val manyEnglish = FriendAdminCommands.cooldownsCleared(3, "NotAmmo", null, "en") as CommandOutcome.Reply

        assertTrue(one.message.plain().endsWith("Ein Freundschaftsanfrage-Cooldown von NotAmmo gegenüber FPNS wurde gelöscht."))
        assertTrue(many.message.plain().endsWith("3 Freundschaftsanfrage-Cooldowns von NotAmmo wurden gelöscht."))
        assertTrue(manyEnglish.message.plain().endsWith("3 friend request cooldowns of NotAmmo were deleted."))
    }

    @Test
    fun `a player has no cooldown towards themself`() {
        val player = UUID.randomUUID()

        val outcome = runBlocking { FriendAdminCommands.clearCooldowns(player, "NotAmmo", player, "NotAmmo", "de") }

        assertTrue(outcome is CommandOutcome.Failure)
    }
}
