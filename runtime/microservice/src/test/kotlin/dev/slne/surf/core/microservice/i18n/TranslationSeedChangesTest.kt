package dev.slne.surf.core.microservice.i18n

import dev.slne.surf.core.core.common.change.ChangeTypes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What the microservice announces after seeding on start, so running servers pick it up. */
class TranslationSeedChangesTest {

    @Test
    fun `one change per language with the seeded keys`() {
        val changes = TranslationsMicroserviceModule.seedChanges(
            mapOf("de" to listOf("demo.a", "demo.b"), "en" to listOf("demo.a"), "fr" to emptyList())
        )

        assertEquals(
            listOf(ChangeTypes.translation("de", listOf("demo.a", "demo.b")), ChangeTypes.translation("en", listOf("demo.a"))),
            changes,
        )
    }

    @Test
    fun `many keys reload the whole language`() {
        val keys = (1..201).map { "demo.k$it" }

        val changes = TranslationsMicroserviceModule.seedChanges(mapOf("de" to keys))

        assertEquals(listOf(ChangeTypes.translation("de")), changes)
    }
}
