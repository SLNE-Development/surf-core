package dev.slne.surf.core.i18n.text

import com.ibm.icu.util.ULocale
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

/** Tests for [TextRenderer]. */
class TextRendererTest {

    /** The renderer under test. */
    private val renderer = TextRenderer()

    /**
     * Parses and renders a text.
     *
     * @param text the text
     * @param language the language tag of the locale
     * @param placeholders the placeholder values
     * @return the rendered component
     */
    private fun render(text: String, language: String = "de", vararg placeholders: Pair<String, Any?>): Component =
        renderer.render(TextParser.parse(text), ULocale.forLanguageTag(language), placeholders.toMap())

    /** Checks that unstyled text is appended without a colour. */
    @Test
    fun `plain text`() {
        assertEquals(buildText { text("Hello") }, render("Hello"))
    }

    /** Checks that an empty text renders an empty component. */
    @Test
    fun `empty text`() {
        assertEquals(buildText { }, render(""))
    }

    /** Checks that every colour style uses the colour of the matching builder function. */
    @Test
    fun `every colour uses its builder function`() {
        val text = TextStyle.entries.filter { it.kind == TextStyle.Kind.COLOR }
            .joinToString("") { "<${it.tag}>${it.tag}</${it.tag}>" }
        val expected = buildText {
            primary("primary")
            secondary("secondary")
            info("info")
            note("note")
            success("success")
            warning("warning")
            error("error")
            variableKey("key")
            variableValue("var")
            spacer("spacer")
            darkSpacer("dark")
        }
        assertEquals(expected, render(text))
    }

    /** Checks that the innermost tag decides the style and the outer style resumes after it. */
    @Test
    fun `innermost tag wins`() {
        val expected = buildText {
            text("a ")
            primary("b ")
            variableValue("c")
            primary(" d")
            text(" e")
        }
        assertEquals(expected, render("a <primary>b <var>c</var> d</primary> e"))
    }

    /** Checks that the prefix tag appends the surf-api prefix. */
    @Test
    fun `prefix tag`() {
        assertEquals(buildText { append(Colors.PREFIX); success("Done") }, render("<prefix/><success>Done</success>"))
    }

    /** Checks that the prefix tags append the prefixes of surf-api's builder functions. */
    @Test
    fun `prefix kinds`() {
        val expected = buildText {
            appendInfoPrefix()
            appendSuccessPrefix()
            appendWarningPrefix()
            appendErrorPrefix()
        }
        assertEquals(expected, render("<info-prefix/><success-prefix/><warning-prefix/><error-prefix/>"))
    }

    /** Checks that decorations add up with the colour and small caps convert the text. */
    @Test
    fun `decorations and small caps`() {
        val expected = buildText {
            primary("Freunde".toSmallCaps(), TextDecoration.BOLD)
            primary(" x")
            text("y", null, TextDecoration.BOLD, TextDecoration.ITALIC)
        }
        assertEquals(
            expected,
            render("<primary><bold><smallcaps>Freunde</smallcaps></bold> x</primary><bold><italic>y</italic></bold>"),
        )
    }

    /** Checks that placeholder text inside small caps is converted too. */
    @Test
    fun `small caps placeholder`() {
        assertEquals(
            buildText { info("Hallo Ammo".toSmallCaps()) },
            render("<info><smallcaps>Hallo {name}</smallcaps></info>", "de", "name" to "Ammo"),
        )
    }

    /** Checks that placeholder text takes the surrounding style and is merged with adjacent text. */
    @Test
    fun `placeholder text takes the surrounding style`() {
        val expected = buildText {
            text("Hi ")
            variableValue("Ammo!")
        }
        assertEquals(expected, render("Hi <var>{name}!</var>", "de", "name" to "Ammo"))
    }

    /** Checks that placeholder values are never parsed. */
    @Test
    fun `placeholder values are not parsed`() {
        assertEquals(
            buildText { text("<error>{x}</error> \\{") },
            render("{v}", "de", "v" to "<error>{x}</error> \\{", "x" to "no"),
        )
    }

    /** Checks that a component value is appended unchanged. */
    @Test
    fun `component values are inserted as-is`() {
        val value = Component.text("Team", NamedTextColor.RED)
        val expected = buildText {
            primary("Join ")
            append(value)
            primary("!")
        }
        assertEquals(expected, render("<primary>Join {team}!</primary>", "de", "team" to value))
    }

    /** Checks that number values are formatted for the locale. */
    @Test
    fun `number values are formatted for the locale`() {
        assertEquals(buildText { text("1.234.567") }, render("{n}", "de", "n" to 1234567))
        assertEquals(buildText { text("1,234,567") }, render("{n}", "en", "n" to 1234567))
        assertEquals(buildText { text("1,5") }, render("{n}", "de", "n" to 1.5))
    }

    /** Checks that missing placeholder values render as the placeholder. */
    @Test
    fun `missing placeholders render literally`() {
        assertEquals(buildText { text("Hi "); variableValue("{name}") }, render("Hi <var>{name}</var>"))
        assertEquals(buildText { text("{name}") }, render("{name}", "de", "name" to null))
        assertEquals(buildText { text("{n}") }, render("{n, plural, other {#}}"))
    }

    /** Checks the shape of a plural choice in German, including `#`. */
    @Test
    fun `plural with count`() {
        val text = "{n, plural, =0 {<error>keine Coins</error>} one {<var>#</var> Coin} other {<var>#</var> Coins}}"
        assertEquals(buildText { error("keine Coins") }, render(text, "de", "n" to 0))
        assertEquals(buildText { variableValue("1"); text(" Coin") }, render(text, "de", "n" to 1))
        assertEquals(buildText { variableValue("1.000"); text(" Coins") }, render(text, "de", "n" to 1000))
    }

    /**
     * Checks the CLDR category chosen for a count in German, English, Polish and Arabic.
     *
     * @param language the language tag
     * @param count the count
     * @param category the expected category
     */
    @ParameterizedTest
    @CsvSource(
        "de, 0, other", "de, 1, one", "de, 2, other", "de, 1.5, other",
        "en, 0, other", "en, 1, one", "en, 2, other", "en, 100, other",
        "pl, 1, one", "pl, 2, few", "pl, 4, few", "pl, 5, many", "pl, 12, many", "pl, 22, few", "pl, 25, many",
        "pl, 1.5, other",
        "ar, 0, zero", "ar, 1, one", "ar, 2, two", "ar, 3, few", "ar, 10, few", "ar, 11, many", "ar, 99, many",
        "ar, 100, other", "ar, 102, other",
    )
    fun `plural categories`(language: String, count: String, category: String) {
        val text = "{n, plural, zero {zero} one {one} two {two} few {few} many {many} other {other}}"
        val number: Number = count.toLongOrNull() ?: count.toDouble()
        assertEquals(buildText { text(category) }, render(text, language, "n" to number))
    }

    /** Checks that an exact match wins over the category. */
    @Test
    fun `exact match wins`() {
        val text = "{n, plural, =1 {exactly one} one {one} other {other}}"
        assertEquals(buildText { text("exactly one") }, render(text, "en", "n" to 1))
        assertEquals(buildText { text("exactly one") }, render(text, "en", "n" to 1.0))
        assertEquals(buildText { text("other") }, render(text, "en", "n" to 2L))
    }

    /** Checks that a category missing from the choice falls back to `other`. */
    @Test
    fun `missing category falls back to other`() {
        assertEquals(buildText { text("5 Coins") }, render("{n, plural, one {# Coin} other {# Coins}}", "pl", "n" to 5))
    }

    /** Checks that a choice without `other` renders as written. */
    @Test
    fun `choice without other renders as written`() {
        assertEquals(buildText { text("{n, plural, one {#}}") }, render("{n, plural, one {#}}", "en", "n" to 1))
    }

    /** Checks that numeric text counts are parsed and non-numeric counts render as the placeholder. */
    @Test
    fun `text counts`() {
        val text = "<var>{n, plural, one {one #} other {other #}}</var>"
        assertEquals(buildText { variableValue("one 1") }, render(text, "en", "n" to "1"))
        assertEquals(buildText { variableValue("other 1,000") }, render(text, "en", "n" to "1000"))
        assertEquals(buildText { variableValue("{n}") }, render(text, "en", "n" to "many"))
        assertEquals(buildText { variableValue("{n}") }, render(text, "en", "n" to Double.NaN))
    }

    /** Checks that `#` refers to the innermost choice and other placeholders work inside branches. */
    @Test
    fun `nested plural choices`() {
        val text = "{a, plural, other {# teams, {b, plural, one {# player} other {# players}} each, {who}}}"
        assertEquals(
            buildText { text("3 teams, 1 player each, Ammo") },
            render(text, "en", "a" to 3, "b" to 1, "who" to "Ammo"),
        )
    }

    /** Checks how malformed input renders. */
    @Test
    fun `malformed input renders literally`() {
        assertEquals(
            buildText {
                text("<foo>x</info>")
                error("unclosed {")
            },
            render("<foo>x</info><error>unclosed \\{"),
        )
        assertEquals(buildText { text("{a b} }") }, render("{a b} }"))
    }

    /** Checks that escapes render as their literal characters. */
    @Test
    fun `escapes render literally`() {
        assertEquals(buildText { text("<primary>{x}\\") }, render("""\<primary>\{x\}\\""", "de", "x" to "no"))
    }
}
