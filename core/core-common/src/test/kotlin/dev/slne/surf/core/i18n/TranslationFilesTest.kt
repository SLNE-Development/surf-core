package dev.slne.surf.core.i18n

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Checks the texts every feature ships in `i18n/<feature>/<language>.yml` (see
 * `docs/translations.md`) with [TranslationFiles], the same check plugins run on their own texts:
 * both languages exist with the same keys and the same placeholders, keys are named after their
 * feature, and every text is well-formed.
 */
class TranslationFilesTest {

    @Test
    fun `the index lists every feature`() {
        assertTrue(DefaultTranslations.features().isNotEmpty(), "i18n/index.txt is missing or empty")
    }

    @Test
    fun `every feature's files are valid`() {
        assertEquals(emptyList<String>(), TranslationFiles.problems(DefaultTranslations.features(), javaClass.classLoader))
    }
}
