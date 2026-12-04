package dev.slne.surf.core.microservice.i18n

import dev.slne.surf.core.microservice.i18n.repository.TranslationRepository
import dev.slne.surf.core.microservice.i18n.repository.TranslationRepository.SeedText
import dev.slne.surf.core.microservice.i18n.repository.TranslationRepository.StoredText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The seeding rules, the same for surf-core's defaults and a plugin's (`seedDefaults`). */
class TranslationSeedPlanTest {

    @Test
    fun `inserts missing keys, refreshes unedited texts and keeps edited ones`() {
        val stored = mapOf(
            ("de" to "demo.same") to StoredText("Gleich", edited = false),
            ("de" to "demo.old") to StoredText("Alt", edited = false),
            ("de" to "demo.edited") to StoredText("Bearbeitet", edited = true),
        )
        val defaults = mapOf(
            "de" to mapOf(
                "demo.same" to "Gleich",
                "demo.old" to "Neu",
                "demo.edited" to "Standard",
                "demo.new" to "Neu hinzugefügt",
            )
        )

        val plan = TranslationRepository.plan(stored, defaults)

        assertEquals(listOf(SeedText("de", "demo.new", "Neu hinzugefügt")), plan.missing)
        assertEquals(listOf(SeedText("de", "demo.old", "Neu")), plan.changed)
    }

    @Test
    fun `edited texts whose placeholders drifted from the default are reported, not touched`() {
        val stored = mapOf(
            ("de" to "demo.greeting") to StoredText("Hallo {player}!", edited = true),
            ("de" to "demo.same") to StoredText("Moin {player}!", edited = true),
        )
        val defaults = mapOf(
            "de" to mapOf(
                "demo.greeting" to "Hallo {name}, willkommen!",
                "demo.same" to "Hallo {player}!",
            )
        )

        val plan = TranslationRepository.plan(stored, defaults)

        assertEquals(listOf(SeedText("de", "demo.greeting", "Hallo {name}, willkommen!")), plan.drifted)
        assertEquals(emptyList<SeedText>(), plan.changed)
        assertEquals(emptyList<SeedText>(), plan.missing)
    }
}
