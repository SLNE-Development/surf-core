package dev.slne.surf.core.paper.deathmessages

import dev.slne.surf.core.i18n.DefaultTranslations
import dev.slne.surf.core.paper.deathmessages.deathmessages.DeathMessageProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The variant counts in the code and the keys in `i18n/deathmessages/de.yml` and `en.yml` are kept twice. */
class DeathMessageKeysTest {
    private val texts = DefaultTranslations.load(javaClass.classLoader)

    @Test
    fun `every variant the code picks exists in every language`() {
        for ((language, keys) in texts) {
            val missing = DeathMessageProvider.keys.filterNot { it in keys }
            assertEquals(emptyList<String>(), missing, "missing in $language")
        }
    }

    @Test
    fun `no variant in the files is beyond the count in the code`() {
        val known = DeathMessageProvider.keys.toSet()
        val prefixes = DeathMessageProvider.variantPrefixes
        for ((language, keys) in texts) {
            val unused = keys.keys.filter { key -> key.substringBeforeLast('.') in prefixes && key !in known }
            assertEquals(emptyList<String>(), unused, "never picked in $language")
        }
    }
}
