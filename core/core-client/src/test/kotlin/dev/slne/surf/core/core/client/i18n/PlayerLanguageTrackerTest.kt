package dev.slne.surf.core.core.client.i18n

import dev.slne.surf.core.api.i18n.event.PlayerLanguageChangeEvent
import java.util.*
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class PlayerLanguageTrackerTest {
    private val player = UUID.randomUUID()

    /** The player's `language:override` language, `null` for `AUTO`. */
    private var override: String? = null

    /** The locale the platform currently reports for the player. */
    private var platformLocale: Locale? = Locale.GERMANY

    private val fired = mutableListOf<PlayerLanguageChangeEvent>()

    @BeforeEach
    fun setUp() {
        PlayerLanguageTracker.languageOf = { _, locale ->
            override ?: locale?.let { if (it.language == "de") "de" else "en" }
        }
        PlayerLanguageTracker.clientLocaleOf = { platformLocale }
        PlayerLanguageTracker.dispatch = { fired += it }
    }

    @AfterEach
    fun tearDown() {
        PlayerLanguageTracker.forget(player)
    }

    private fun assertFired(previous: String, new: String) {
        assertEquals(1, fired.size, "events: $fired")
        val event = fired.single()
        assertEquals(player, event.playerUuid)
        assertEquals(previous, event.previousLanguage)
        assertEquals(new, event.newLanguage)
    }

    @Test
    fun `tracking a player fires nothing`() {
        override = "en"
        PlayerLanguageTracker.track(player)

        assertTrue(PlayerLanguageTracker.isTracked(player))
        assertTrue(fired.isEmpty())
    }

    @Test
    fun `changing the override fires the previous and the new language`() {
        PlayerLanguageTracker.track(player)

        override = "en"
        PlayerLanguageTracker.refresh(player)

        assertFired(previous = "de", new = "en")
    }

    @Test
    fun `an override to the language the player already has fires nothing`() {
        PlayerLanguageTracker.track(player)

        override = "de"
        PlayerLanguageTracker.refresh(player)

        assertTrue(fired.isEmpty())
    }

    @Test
    fun `a new client locale changes the language while there is no override`() {
        PlayerLanguageTracker.track(player)

        PlayerLanguageTracker.onClientLocaleChanged(player, Locale.US)

        assertFired(previous = "de", new = "en")
    }

    @Test
    fun `a new client locale changes nothing while there is an override`() {
        override = "de"
        PlayerLanguageTracker.track(player)

        PlayerLanguageTracker.onClientLocaleChanged(player, Locale.US)

        assertTrue(fired.isEmpty())
    }

    @Test
    fun `a locale of the same language fires nothing`() {
        PlayerLanguageTracker.track(player)

        PlayerLanguageTracker.onClientLocaleChanged(player, Locale.forLanguageTag("de-AT"))

        assertTrue(fired.isEmpty())
    }

    @Test
    fun `the same change is fired once`() {
        PlayerLanguageTracker.track(player)

        override = "en"
        PlayerLanguageTracker.refresh(player)
        PlayerLanguageTracker.refresh(player)

        assertFired(previous = "de", new = "en")
    }

    @Test
    fun `players that are not tracked fire nothing`() {
        override = "en"
        PlayerLanguageTracker.refresh(player)
        PlayerLanguageTracker.onClientLocaleChanged(player, Locale.US)

        assertFalse(PlayerLanguageTracker.isTracked(player))
        assertTrue(fired.isEmpty())
    }

    @Test
    fun `a forgotten player fires nothing`() {
        PlayerLanguageTracker.track(player)
        PlayerLanguageTracker.forget(player)

        override = "en"
        PlayerLanguageTracker.refresh(player)

        assertTrue(fired.isEmpty())
    }

    @Test
    fun `the first known language of a player tracked without one is the baseline`() {
        platformLocale = null
        PlayerLanguageTracker.track(player)

        PlayerLanguageTracker.onClientLocaleChanged(player, Locale.US)
        assertTrue(fired.isEmpty())

        PlayerLanguageTracker.onClientLocaleChanged(player, Locale.GERMANY)
        assertFired(previous = "en", new = "de")
    }
}
