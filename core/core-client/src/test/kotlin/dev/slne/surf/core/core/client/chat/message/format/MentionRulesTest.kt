package dev.slne.surf.core.core.client.chat.message.format

import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class MentionRulesTest {
    private val admin = UUID.randomUUID()
    private val player1 = UUID.randomUUID()
    private val player2 = UUID.randomUUID()
    private val moderator = UUID.randomUUID()

    /** DevAdmin is vanished with priority 2. */
    private var vanished = mapOf(admin to 2)
    private val visibility = PlayerVisibility { vanished[it] }

    private fun normal(uuid: UUID) = PlayerViewer(uuid, { false })
    private fun staff(uuid: UUID, priority: Int) =
        PlayerViewer(uuid, { it == CorePermissions.Vanish.TEAM_VANISH }) {
            sequenceOf("${CorePermissions.Vanish.VANISH_PRIORITY}.$priority")
        }

    private fun decide(sender: PlayerViewer, viewer: PlayerViewer, mentioned: UUID) =
        MentionRules.decide(visibility, sender, viewer, mentioned)

    @Test
    fun `a vanished player is plain text for viewers who cannot see them`() {
        assertEquals(
            MentionDecision(highlight = false, ping = false),
            decide(normal(player1), normal(player2), admin)
        )
        // Also for the sender who typed the name.
        assertEquals(
            MentionDecision(highlight = false, ping = false),
            decide(normal(player1), normal(player1), admin)
        )
    }

    @Test
    fun `a vanished player is not pinged by a sender who cannot see them`() {
        assertEquals(
            MentionDecision(highlight = true, ping = false),
            decide(normal(player1), staff(admin, 2), admin)
        )
    }

    @Test
    fun `a vanished player is pinged by a sender who can see them`() {
        assertEquals(
            MentionDecision(highlight = true, ping = true),
            decide(staff(moderator, 2), staff(admin, 2), admin)
        )
    }

    @Test
    fun `staff with a lower priority do not see the mention highlighted`() {
        assertEquals(
            MentionDecision(highlight = false, ping = false),
            decide(normal(player1), staff(moderator, 1), admin)
        )
        assertEquals(
            MentionDecision(highlight = true, ping = false),
            decide(normal(player1), staff(moderator, 2), admin)
        )
    }

    @Test
    fun `a visible player is highlighted for everybody and pinged`() {
        vanished = emptyMap()

        assertEquals(MentionDecision(highlight = true, ping = false), decide(normal(player1), normal(player2), admin))
        assertEquals(MentionDecision(highlight = true, ping = true), decide(normal(player1), normal(admin), admin))
    }

    @Test
    fun `only the mentioned viewer is pinged`() {
        assertEquals(
            MentionDecision(highlight = true, ping = false),
            MentionRules.decide(player2, player1, viewerCanSeeMentioned = true, senderCanSeeMentioned = true)
        )
    }
}

class MentionPatternTest {
    private val pattern = MentionRules.mentionPattern(listOf("ben", "max"))!!

    private fun mentions(message: String): List<String> {
        val matcher = pattern.matcher(message)
        return buildList { while (matcher.find()) add(matcher.group()) }
    }

    @Test
    fun `whole names are mentions, with or without at`() {
        org.junit.jupiter.api.Assertions.assertEquals(listOf("Ben", "@max"), mentions("hallo Ben und @max!"))
    }

    @Test
    fun `names inside words are no mentions`() {
        org.junit.jupiter.api.Assertions.assertEquals(emptyList<String>(), mentions("leben geben Klimax foo@Ben Benny"))
    }

    @Test
    fun `nobody online means no pattern`() {
        org.junit.jupiter.api.Assertions.assertNull(MentionRules.mentionPattern(emptyList()))
    }
}
