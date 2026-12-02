package dev.slne.surf.core.i18n

import java.net.URLClassLoader
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TranslationFilesCheckTest {

    private fun bundle(vararg files: Pair<String, String>): ClassLoader {
        val root = Files.createTempDirectory("i18n-check")
        for ((path, text) in files) {
            val file: Path = root.resolve(path)
            file.parent.createDirectories()
            file.writeText(text)
        }
        return URLClassLoader(arrayOf(root.toUri().toURL()), null)
    }

    @Test
    fun `valid files have no problems`() {
        val loader = bundle(
            "i18n/demo/de.yml" to "demo.hello: '<info>Hallo {player}!</info>'\n",
            "i18n/demo/en.yml" to "demo.hello: '<info>Hello {player}!</info>'\n",
        )
        assertEquals(emptyList<String>(), TranslationFiles.problems(listOf("demo"), loader))
    }

    @Test
    fun `reports every kind of problem`() {
        val loader = bundle(
            "i18n/demo/de.yml" to """
                demo.hello: 'Hallo {player}!'
                demo.only-german: 'Nur deutsch'
                other.key: 'Falscher Namensraum'
                demo.broken: '<info>offen'
            """.trimIndent(),
            "i18n/demo/en.yml" to """
                demo.hello: 'Hello {name}!'
                other.key: 'Wrong namespace'
                demo.broken: '<info>open'
            """.trimIndent(),
        )
        val problems = TranslationFiles.problems(listOf("demo"), loader)

        assertTrue(problems.any { "other.key does not start with 'demo.'" in it }, problems.toString())
        assertTrue(problems.any { "en.yml lacks demo.only-german" in it }, problems.toString())
        assertTrue(problems.any { it.startsWith("de demo.broken:") }, problems.toString())
        assertTrue(problems.any { it.startsWith("demo.hello: de uses [player], en uses [name]") }, problems.toString())
    }

    @Test
    fun `reports a missing language and an invalid namespace`() {
        val loader = bundle("i18n/demo/de.yml" to "demo.hello: 'Hallo'\n")

        assertEquals(listOf("i18n/demo/en.yml is missing"), TranslationFiles.problems(listOf("demo"), loader))
        assertEquals(1, TranslationFiles.problems(listOf("Demo_Plugin"), loader).size)
    }
}
