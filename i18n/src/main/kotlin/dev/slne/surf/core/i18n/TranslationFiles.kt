package dev.slne.surf.core.i18n

import dev.slne.surf.core.i18n.text.TextParser

/**
 * Checks text files in `i18n/<namespace>/<language>.yml`, the way surf-core checks its own
 * (`TranslationFilesTest`). Meant for the tests of plugins that register their texts with
 * `SurfTranslationsApi.registerTranslations` (`docs/translations.md`):
 *
 * ```kotlin
 * @Test
 * fun `translation files are valid`() {
 *     assertEquals(emptyList<String>(), TranslationFiles.problems(listOf("lobby"), javaClass.classLoader))
 * }
 * ```
 *
 * Returns problems instead of throwing, so it works with any test framework.
 */
object TranslationFiles {

    /**
     * Every problem of the files of [namespaces], one readable line each; empty if they are fine:
     * - the namespace is no valid name ([TranslationNamespaces.isValid]),
     * - a supported language ([Languages.SUPPORTED]) has no file, or a file is no YAML map,
     * - a key does not start with `<namespace>.`,
     * - a key misses in one of the languages,
     * - a text is malformed (unclosed tag, broken placeholder, …),
     * - a text uses other placeholders than its German text.
     *
     * @param namespaces the namespaces (folders under `i18n/`) to check
     * @param classLoader the class loader holding the files (the test's own, `javaClass.classLoader`)
     */
    fun problems(namespaces: Collection<String>, classLoader: ClassLoader): List<String> =
        namespaces.flatMap { problems(it, classLoader) }

    /** The problems of the files of one [namespace], see [problems]. */
    fun problems(namespace: String, classLoader: ClassLoader): List<String> = buildList {
        if (!TranslationNamespaces.isValid(namespace)) {
            add("'$namespace' is no valid namespace (lowercase letters, digits and '-')")
            return@buildList
        }

        val files = Languages.SUPPORTED.associateWith { language ->
            try {
                DefaultTranslations.featureFiles(namespace, classLoader, listOf(language)).singleOrNull()?.texts
            } catch (e: IllegalArgumentException) {
                add(e.message ?: "${DefaultTranslations.ROOT}/$namespace/$language.yml is malformed")
                emptyMap()
            }
        }

        for ((language, texts) in files) {
            val file = "${DefaultTranslations.ROOT}/$namespace/$language.yml"
            if (texts == null) {
                add("$file is missing")
                continue
            }
            if (texts.isEmpty()) add("$file has no texts")

            texts.keys.filterNot { TranslationNamespaces.contains(namespace, it) }
                .forEach { add("$file: $it does not start with '$namespace.'") }

            texts.forEach { (key, text) ->
                TextParser.validate(text).forEach { add("$language $key: ${it.type} at ${it.offset}: ${it.source}") }
            }
        }

        val present = files.filterValues { it != null }.mapValues { it.value.orEmpty() }
        val allKeys = present.values.flatMap { it.keys }.toSortedSet()
        for (key in allKeys) {
            present.filterValues { key !in it }.keys
                .forEach { add("${DefaultTranslations.ROOT}/$namespace/$it.yml lacks $key") }
        }

        val reference = present[Languages.FALLBACK] ?: return@buildList
        for ((language, texts) in present) {
            if (language == Languages.FALLBACK) continue
            for ((key, text) in texts) {
                val expected = reference[key]?.let { TextParser.parse(it).placeholderNames } ?: continue
                val actual = TextParser.parse(text).placeholderNames
                if (expected != actual) add("$key: ${Languages.FALLBACK} uses $expected, $language uses $actual")
            }
        }
    }
}
