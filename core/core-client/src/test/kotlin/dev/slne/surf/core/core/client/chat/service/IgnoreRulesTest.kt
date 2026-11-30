package dev.slne.surf.core.core.client.chat.service

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.TestTranslations
import java.util.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class IgnoreRulesTest {
    private val player = UUID.randomUUID()
    private val target = UUID.randomUUID()

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    private fun refusal(key: String?, language: String) =
        SurfTranslations.translate(language, key!!, "player" to "Keviro").plain().substringAfter("| ")

    @Test
    fun `an ignore blocks messages of normal players`() {
        assertTrue(IgnoreRules.blocksMessage(ignoresSender = true) { false })
    }

    @Test
    fun `an ignore does not block messages of team members`() {
        assertFalse(IgnoreRules.blocksMessage(ignoresSender = true) { true })
    }

    @Test
    fun `without an ignore nothing is blocked and the exemption is not asked`() {
        assertFalse(IgnoreRules.blocksMessage(ignoresSender = false) { error("must not be asked") })
    }

    @Test
    fun `team members cannot be ignored`() {
        val key = IgnoreRules.ignoreRefusal(player, target, alreadyIgnored = false) { true }

        assertEquals("Du kannst Keviro nicht ignorieren.", refusal(key, "de"))
        assertEquals("You cannot ignore Keviro.", refusal(key, "en"))
    }

    @Test
    fun `normal players can be ignored`() {
        assertNull(IgnoreRules.ignoreRefusal(player, target, alreadyIgnored = false) { false })
    }

    @Test
    fun `ignoring yourself or twice is refused before the exemption is asked`() {
        assertEquals(
            "Du kannst dich nicht selbst ignorieren.",
            refusal(IgnoreRules.ignoreRefusal(player, player, alreadyIgnored = false) { error("must not be asked") }, "de")
        )
        assertEquals(
            "Du ignorierst Keviro bereits.",
            refusal(IgnoreRules.ignoreRefusal(player, target, alreadyIgnored = true) { error("must not be asked") }, "de")
        )
        assertEquals(
            "You already ignore Keviro.",
            refusal(IgnoreRules.ignoreRefusal(player, target, alreadyIgnored = true) { error("must not be asked") }, "en")
        )
    }
}
