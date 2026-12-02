package dev.slne.surf.core.i18n

import dev.slne.surf.api.core.messages.adventure.buildText
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** Tests for [Translator]. */
class TranslatorTest {

    /** A bundle with German, English and Polish texts. */
    private val bundle = TranslationBundle().apply {
        replaceAll(
            mapOf(
                "de" to mapOf(
                    "coins" to "<var>{n, plural, one {# Münze} other {# Münzen}}</var>",
                    "only.de" to "Nur Deutsch {x}",
                ),
                "en" to mapOf("coins" to "<var>{n, plural, one {# coin} other {# coins}}</var>"),
                "pl" to mapOf("coins" to "{n, plural, one {# moneta} few {# monety} many {# monet} other {# monety}}"),
            ),
        )
    }

    /** The translator under test. */
    private val translator = Translator(bundle)

    /** Checks that the requested language is used when it has the key. */
    @Test
    fun `requested language`() {
        assertEquals(buildText { variableValue("1 coin") }, translator.translate("coins", "en", "n" to 1))
        assertEquals(buildText { variableValue("1,000 coins") }, translator.translate("coins", "en", "n" to 1000))
        assertEquals(buildText { text("5 monet") }, translator.translate("coins", "pl", "n" to 5))
        assertEquals(buildText { text("3 monety") }, translator.translate("coins", "pl", mapOf("n" to 3)))
    }

    /** Checks that a key missing in the requested language falls back to German with German rules. */
    @Test
    fun `fallback to German`() {
        assertEquals(buildText { text("Nur Deutsch 1.500") }, translator.translate("only.de", "en", "x" to 1500))
        assertEquals(buildText { variableValue("1.000 Münzen") }, translator.translate("coins", "fr", "n" to 1000))
    }

    /** Checks that a key without any text renders as the unparsed key. */
    @Test
    fun `missing key renders the key`() {
        assertEquals(buildText { text("missing.<error>{key}") }, translator.translate("missing.<error>{key}", "en"))
    }

    /** Checks that a different fallback language can be configured. */
    @Test
    fun `custom fallback language`() {
        val english = Translator(bundle, fallbackLanguage = "en")
        assertEquals(buildText { variableValue("2 coins") }, english.translate("coins", "fr", "n" to 2))
        assertEquals(buildText { text("only.de") }, english.translate("only.de", "fr"))
    }

    /** Checks that live updates to the bundle are visible to the translator. */
    @Test
    fun `live updates`() {
        bundle.set("en", "only.de", "English {x}")
        assertEquals(buildText { text("English y") }, translator.translate("only.de", "en", "x" to "y"))
        bundle.remove("en", "only.de")
        assertEquals(buildText { text("Nur Deutsch y") }, translator.translate("only.de", "en", "x" to "y"))
    }

    /** Checks that a component placeholder is inserted unchanged. */
    @Test
    fun `component placeholder`() {
        val value = Component.text("Ammo")
        assertEquals(buildText { text("Nur Deutsch "); append(value) }, translator.translate("only.de", "de", "x" to value))
    }
}
