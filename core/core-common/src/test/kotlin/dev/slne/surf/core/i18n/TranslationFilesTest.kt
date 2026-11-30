package dev.slne.surf.core.i18n

import dev.slne.surf.core.i18n.text.TextParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Checks the texts every feature ships in `i18n/<feature>/<language>.yml` (see
 * `docs/translations.md`): both languages exist with the same keys and the same placeholders,
 * keys are named after their feature, and every text is well-formed.
 */
class TranslationFilesTest {

    private val files = DefaultTranslations.files()

    @Test
    fun `the index lists every feature`() {
        assertTrue(DefaultTranslations.features().isNotEmpty(), "i18n/index.txt is missing or empty")
    }

    @Test
    fun `every feature ships every language`() {
        val problems = DefaultTranslations.features().flatMap { feature ->
            Languages.SUPPORTED.filter { language -> files.none { it.feature == feature && it.language == language } }
                .map { "i18n/$feature/$it.yml is missing" }
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test
    fun `keys start with their feature`() {
        val problems = files.flatMap { file ->
            file.texts.keys.filterNot { it.startsWith("${file.feature}.") }
                .map { "i18n/${file.feature}/${file.language}.yml: $it does not start with '${file.feature}.'" }
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test
    fun `every key exists in every language`() {
        val problems = files.groupBy { it.feature }.flatMap { (feature, featureFiles) ->
            val keysByLanguage = featureFiles.associate { it.language to it.texts.keys }
            val allKeys = keysByLanguage.values.flatten().toSortedSet()
            allKeys.flatMap { key ->
                Languages.SUPPORTED.filter { key !in keysByLanguage[it].orEmpty() }
                    .map { "i18n/$feature/$it.yml lacks $key" }
            }
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test
    fun `every text is well-formed`() {
        val problems = files.flatMap { file ->
            file.texts.flatMap { (key, text) ->
                TextParser.validate(text).map { "${file.language} $key: ${it.type} at ${it.offset}: ${it.source}" }
            }
        }
        assertEquals(emptyList<String>(), problems)
    }

    @Test
    fun `every language uses the same placeholders`() {
        val byLanguage = Languages.SUPPORTED.associateWith { language ->
            files.filter { it.language == language }.flatMap { it.texts.entries }.associate { it.key to it.value }
        }
        val reference = byLanguage.getValue(Languages.FALLBACK)

        val problems = Languages.SUPPORTED.filter { it != Languages.FALLBACK }.flatMap { language ->
            byLanguage.getValue(language).mapNotNull { (key, text) ->
                val expected = reference[key]?.let { TextParser.parse(it).placeholderNames } ?: return@mapNotNull null
                val actual = TextParser.parse(text).placeholderNames
                if (expected == actual) null else "$key: ${Languages.FALLBACK} uses $expected, $language uses $actual"
            }
        }
        assertEquals(emptyList<String>(), problems)
    }
}
