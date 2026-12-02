package dev.slne.surf.core.i18n

import dev.slne.surf.core.i18n.text.TextNode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Tests for [TranslationBundle]. */
class TranslationBundleTest {

    /** Checks that a stored text is returned as stored and parsed. */
    @Test
    fun `set stores the text and its parsed form`() {
        val bundle = TranslationBundle()
        bundle.set("en", "greeting", "Hi {name}")
        assertEquals("Hi {name}", bundle.text("en", "greeting"))
        assertEquals(
            listOf(TextNode.Literal("Hi "), TextNode.Placeholder("name")),
            bundle.parsed("en", "greeting")?.nodes,
        )
        assertNull(bundle.text("de", "greeting"))
        assertNull(bundle.text("en", "other"))
    }

    /** Checks that setting a key again overwrites it. */
    @Test
    fun `set overwrites`() {
        val bundle = TranslationBundle()
        bundle.set("en", "a", "one")
        bundle.set("en", "a", "two")
        assertEquals("two", bundle.text("en", "a"))
    }

    /** Checks that removing a key removes only that key and forgets empty languages. */
    @Test
    fun `remove deletes one key`() {
        val bundle = TranslationBundle()
        bundle.set("en", "a", "A")
        bundle.set("en", "b", "B")
        bundle.set("de", "a", "A")
        assertTrue(bundle.remove("en", "a"))
        assertFalse(bundle.remove("en", "a"))
        assertFalse(bundle.remove("pl", "a"))
        assertNull(bundle.text("en", "a"))
        assertEquals("B", bundle.text("en", "b"))
        assertEquals("A", bundle.text("de", "a"))
        assertTrue(bundle.remove("de", "a"))
        assertEquals(setOf("en"), bundle.languages())
    }

    /** Checks that a full replace drops everything not in the new texts. */
    @Test
    fun `replaceAll swaps every language`() {
        val bundle = TranslationBundle()
        bundle.set("en", "old", "Old")
        bundle.set("pl", "x", "X")
        bundle.replaceAll(mapOf("en" to mapOf("new" to "New"), "de" to mapOf("neu" to "Neu"), "fr" to emptyMap()))
        assertNull(bundle.text("en", "old"))
        assertNull(bundle.text("pl", "x"))
        assertEquals("New", bundle.text("en", "new"))
        assertEquals(setOf("en", "de"), bundle.languages())
        assertEquals(setOf("neu"), bundle.keys("de"))
    }

    /** Checks that a language replace leaves other languages unchanged. */
    @Test
    fun `replaceLanguage swaps one language`() {
        val bundle = TranslationBundle()
        bundle.set("en", "old", "Old")
        bundle.set("de", "alt", "Alt")
        bundle.replaceLanguage("en", mapOf("new" to "New"))
        assertNull(bundle.text("en", "old"))
        assertEquals("New", bundle.text("en", "new"))
        assertEquals("Alt", bundle.text("de", "alt"))
        bundle.replaceLanguage("de", emptyMap())
        assertEquals(setOf("en"), bundle.languages())
    }

    /** Checks that single-key changes after a full replace apply to the replaced contents. */
    @Test
    fun `set after replaceAll applies to new contents`() {
        val bundle = TranslationBundle()
        bundle.replaceAll(mapOf("en" to mapOf("a" to "A")))
        bundle.set("en", "b", "B")
        assertEquals(setOf("a", "b"), bundle.keys("en"))
    }

    /** Checks that concurrent writes and reads neither fail nor lose single-key writes. */
    @Test
    fun `concurrent access`() {
        val bundle = TranslationBundle()
        val pool = Executors.newFixedThreadPool(8)
        val tasks = (0 until 8).map { thread ->
            pool.submit {
                repeat(500) { i ->
                    bundle.set("en", "k$thread-$i", "v$i")
                    bundle.parsed("en", "k$thread-${i / 2}")
                    bundle.languages()
                }
            }
        }
        tasks.forEach { it.get(30, TimeUnit.SECONDS) }
        pool.shutdown()
        assertEquals(8 * 500, bundle.keys("en").size)
    }
}
