package dev.slne.surf.core.i18n.text

import dev.slne.surf.core.i18n.text.TextNode.Literal
import dev.slne.surf.core.i18n.text.TextNode.Placeholder
import dev.slne.surf.core.i18n.text.TextNode.Plural
import dev.slne.surf.core.i18n.text.TextNode.PluralCount
import dev.slne.surf.core.i18n.text.TextNode.Prefix
import dev.slne.surf.core.i18n.text.TextNode.Styled
import dev.slne.surf.core.i18n.text.TextProblem.Type
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource

/** Tests for [TextParser]. */
class TextParserTest {

    /**
     * Parses a text and asserts that it has no problems.
     *
     * @param text the text to parse
     * @return the parsed nodes
     */
    private fun parseClean(text: String): List<TextNode> {
        val parsed = TextParser.parse(text)
        assertEquals(emptyList<TextProblem>(), parsed.problems, "problems of '$text'")
        return parsed.nodes
    }

    /**
     * Returns the problem types of a text.
     *
     * @param text the text to validate
     * @return the types in offset order
     */
    private fun problemTypes(text: String): List<Type> = TextParser.validate(text).map { it.type }

    /** Checks that plain text becomes one literal. */
    @Test
    fun `plain text is one literal`() {
        assertEquals(listOf(Literal("Hello world")), parseClean("Hello world"))
    }

    /** Checks that an empty text has no nodes. */
    @Test
    fun `empty text has no nodes`() {
        assertEquals(emptyList<TextNode>(), parseClean(""))
    }

    /**
     * Checks that every style tag opens a styled span.
     *
     * @param style the style under test
     */
    @ParameterizedTest
    @EnumSource(TextStyle::class)
    fun `every style tag is recognised`(style: TextStyle) {
        assertEquals(
            listOf(Literal("a "), Styled(style, listOf(Literal("b"))), Literal(" c")),
            parseClean("a <${style.tag}>b</${style.tag}> c"),
        )
    }

    /** Checks the tag names of the styles. */
    @Test
    fun `style tag names`() {
        assertEquals(
            listOf(
                "primary", "secondary", "info", "note", "success", "warning", "error", "key", "var", "spacer", "dark",
                "bold", "italic", "underlined", "strikethrough", "smallcaps",
            ),
            TextStyle.entries.map { it.tag },
        )
    }

    /** Checks the tag names of the prefixes. */
    @Test
    fun `prefix tag names`() {
        assertEquals(
            listOf("prefix", "info-prefix", "success-prefix", "warning-prefix", "error-prefix"),
            PrefixKind.entries.map { it.tag },
        )
    }

    /** Checks that colour and decoration tags nest in any order. */
    @Test
    fun `decorations nest with colours`() {
        assertEquals(
            listOf(
                Styled(
                    TextStyle.PRIMARY,
                    listOf(Styled(TextStyle.BOLD, listOf(Styled(TextStyle.SMALL_CAPS, listOf(Literal("Freunde")))))),
                ),
            ),
            parseClean("<primary><bold><smallcaps>Freunde</smallcaps></bold></primary>"),
        )
    }

    /** Checks that tags nest. */
    @Test
    fun `tags nest`() {
        assertEquals(
            listOf(
                Styled(
                    TextStyle.PRIMARY,
                    listOf(Literal("a"), Styled(TextStyle.VAR, listOf(Literal("b"))), Literal("c")),
                ),
            ),
            parseClean("<primary>a<var>b</var>c</primary>"),
        )
    }

    /** Checks that `<prefix/>` becomes a prefix node. */
    @Test
    fun `prefix tag`() {
        assertEquals(listOf(Prefix(PrefixKind.DEFAULT), Literal("Hi")), parseClean("<prefix/>Hi"))
    }

    /** Checks that every prefix tag becomes a prefix node of its kind. */
    @ParameterizedTest
    @EnumSource(PrefixKind::class)
    fun `every prefix tag is recognised`(kind: PrefixKind) {
        assertEquals(listOf(Prefix(kind), Literal("Hi")), parseClean("<${kind.tag}/>Hi"))
    }

    /** Checks that a prefix tag written as an opening or closing tag is unknown. */
    @Test
    fun `prefix tags must be self-closing`() {
        assertEquals(listOf(Type.UNKNOWN_TAG, Type.UNKNOWN_TAG), problemTypes("<error-prefix>x</error-prefix>"))
    }

    /** Checks that a placeholder becomes a placeholder node and whitespace around its name is allowed. */
    @Test
    fun `placeholders`() {
        assertEquals(
            listOf(Literal("Hi "), Placeholder("player_1"), Literal("!"), Placeholder("x")),
            parseClean("Hi {player_1}!{ x }"),
        )
    }

    /** Checks that a plural choice keeps its branches and turns `#` into a count. */
    @Test
    fun `plural choice`() {
        assertEquals(
            listOf(
                Plural(
                    "count",
                    listOf(
                        PluralBranch(PluralSelector.Exact(0.toBigDecimal()), listOf(Literal("no coins"))),
                        PluralBranch(PluralSelector.Category("one"), listOf(PluralCount, Literal(" Coin"))),
                        PluralBranch(PluralSelector.Category("other"), listOf(PluralCount, Literal(" Coins"))),
                    ),
                ),
            ),
            parseClean("{count, plural, =0 {no coins} one {# Coin} other {# Coins}}"),
        )
    }

    /** Checks that every CLDR category and decimal exact matches are accepted as selectors. */
    @Test
    fun `all plural selectors`() {
        val nodes = parseClean("{n,plural,zero{a}one{b}two{c}few{d}many{e}=-1.50{f}other{g}}")
        val plural = nodes.single() as Plural
        assertEquals(
            listOf(
                PluralSelector.Category("zero"),
                PluralSelector.Category("one"),
                PluralSelector.Category("two"),
                PluralSelector.Category("few"),
                PluralSelector.Category("many"),
                PluralSelector.Exact("-1.5".toBigDecimal()),
                PluralSelector.Category("other"),
            ),
            plural.branches.map { it.selector },
        )
    }

    /** Checks that plural branches may contain tags, placeholders and nested plural choices. */
    @Test
    fun `plural branches contain tags and placeholders`() {
        val plural = parseClean(
            "{n, plural, one {<var>#</var> {item}} other {{m, plural, other {#}} items}}",
        ).single() as Plural
        assertEquals(
            listOf(Styled(TextStyle.VAR, listOf(PluralCount)), Literal(" "), Placeholder("item")),
            plural.branches[0].children,
        )
        assertEquals(
            listOf(
                Plural("m", listOf(PluralBranch(PluralSelector.Category("other"), listOf(PluralCount)))),
                Literal(" items"),
            ),
            plural.branches[1].children,
        )
    }

    /** Checks that `#` outside a plural branch is literal. */
    @Test
    fun `hash outside plural is literal`() {
        assertEquals(listOf(Literal("#1 place")), parseClean("#1 place"))
    }

    /** Checks the four escapes. */
    @Test
    fun `escapes produce literals`() {
        assertEquals(
            listOf(Literal("<primary> {name} \\ x")),
            parseClean("""\<primary> \{name\} \\ x"""),
        )
    }

    /** Checks that a backslash before another character is kept. */
    @Test
    fun `backslash before other characters is literal`() {
        assertEquals(listOf(Literal("""a\nb\""")), parseClean("""a\nb\"""))
    }

    /** Checks that escapes work inside plural branches. */
    @Test
    fun `escapes inside plural branches`() {
        val plural = parseClean("""{n, plural, other {\{#\}}}""").single() as Plural
        assertEquals(listOf(Literal("{"), PluralCount, Literal("}")), plural.branches.single().children)
    }

    /** Checks that a `<` which does not form a tag is literal and not a problem. */
    @Test
    fun `less-than without a tag is literal`() {
        assertEquals(listOf(Literal("a < b <3 <")), parseClean("a < b <3 <"))
    }

    /** Checks that unknown tags stay literal and are reported. */
    @Test
    fun `unknown tags are literal`() {
        val parsed = TextParser.parse("<blnk>x</blnk><prefix><primary/></prefix></prefix/>")
        assertEquals(listOf(Literal("<blnk>x</blnk><prefix><primary/></prefix></prefix/>")), parsed.nodes)
        assertEquals(List(6) { Type.UNKNOWN_TAG }, parsed.problems.map { it.type })
        assertEquals(listOf(0, 7, 14, 22, 32, 41), parsed.problems.map { it.offset })
        assertEquals("<blnk>", parsed.problems.first().source)
    }

    /** Checks that tag names are case-sensitive. */
    @Test
    fun `tag names are case-sensitive`() {
        assertEquals(listOf(Type.UNKNOWN_TAG, Type.UNKNOWN_TAG), problemTypes("<Primary>x</Primary>"))
    }

    /** Checks that an unclosed tag ends at the end of the text. */
    @Test
    fun `unclosed tag closes at end`() {
        val parsed = TextParser.parse("a <error>b")
        assertEquals(listOf(Literal("a "), Styled(TextStyle.ERROR, listOf(Literal("b")))), parsed.nodes)
        assertEquals(listOf(TextProblem(Type.UNCLOSED_TAG, 2, "<error>")), parsed.problems)
    }

    /** Checks that an unclosed tag inside a plural branch ends with the branch. */
    @Test
    fun `unclosed tag closes at end of branch`() {
        val parsed = TextParser.parse("{n, plural, other {<var>#}} after")
        val plural = parsed.nodes.first() as Plural
        assertEquals(listOf(Styled(TextStyle.VAR, listOf(PluralCount))), plural.branches.single().children)
        assertEquals(Literal(" after"), parsed.nodes[1])
        assertEquals(listOf(Type.UNCLOSED_TAG), parsed.problems.map { it.type })
    }

    /** Checks that a stray closing tag stays literal and is reported. */
    @Test
    fun `stray closing tag is literal`() {
        val parsed = TextParser.parse("a</info>b")
        assertEquals(listOf(Literal("a</info>b")), parsed.nodes)
        assertEquals(listOf(TextProblem(Type.STRAY_CLOSING_TAG, 1, "</info>")), parsed.problems)
    }

    /** Checks that closing an outer tag also closes the inner tags and reports them. */
    @Test
    fun `misnested closing tag closes inner tags`() {
        val parsed = TextParser.parse("<primary>a<var>b</primary>c</var>")
        assertEquals(
            listOf(
                Styled(TextStyle.PRIMARY, listOf(Literal("a"), Styled(TextStyle.VAR, listOf(Literal("b"))))),
                Literal("c</var>"),
            ),
            parsed.nodes,
        )
        assertEquals(listOf(Type.UNCLOSED_TAG, Type.STRAY_CLOSING_TAG), parsed.problems.map { it.type })
    }

    /** Checks that a tag opened outside a plural choice cannot be closed inside a branch. */
    @Test
    fun `branch cannot close outer tag`() {
        val parsed = TextParser.parse("<info>{n, plural, other {x</info>}}</info>")
        val styled = parsed.nodes.single() as Styled
        val plural = styled.children.single() as Plural
        assertEquals(listOf(Literal("x</info>")), plural.branches.single().children)
        assertEquals(listOf(Type.STRAY_CLOSING_TAG), parsed.problems.map { it.type })
    }

    /** Checks that malformed placeholders and plural choices are one literal and one problem. */
    @Test
    fun `invalid placeholders are literal up to the matching brace`() {
        for (
        text in listOf(
            "{}", "{ }", "{1x}", "{a b}", "{a,}", "{a, plural}", "{a, select, x {y}}",
            "{n, plural, lots {x} other {y}}",
            "{n, plural, = 1 {x} other {y}}",
            "{n, plural, other x}",
            "{n, plural, other {\\}} x}",
        )
        ) {
            val parsed = TextParser.parse("$text!")
            assertEquals(listOf(Literal("$text!")), parsed.nodes, "nodes of '$text'")
            assertEquals(listOf(TextProblem(Type.INVALID_PLACEHOLDER, 0, text)), parsed.problems, "problems of '$text'")
        }
    }

    /** Checks that a placeholder whose brace is never closed is literal to the end. */
    @Test
    fun `unclosed placeholders are literal to the end`() {
        for (text in listOf("{a", "{n, plural, other {x}", "{n, plural, other {x", "{n, plural, other {<foo>}<info>")) {
            val parsed = TextParser.parse("a $text")
            assertEquals(listOf(Literal("a $text")), parsed.nodes, "nodes of '$text'")
            assertEquals(listOf(TextProblem(Type.INVALID_PLACEHOLDER, 2, text)), parsed.problems, "problems of '$text'")
        }
    }

    /** Checks that a plural choice without `other` is literal and reported once. */
    @Test
    fun `missing other branch is literal`() {
        val parsed = TextParser.parse("{n, plural, one {x}} y")
        assertEquals(listOf(Literal("{n, plural, one {x}} y")), parsed.nodes)
        assertEquals(listOf(TextProblem(Type.MISSING_PLURAL_OTHER, 0, "{n, plural, one {x}}")), parsed.problems)
    }

    /** Checks that an invalid placeholder inside a branch only affects that branch. */
    @Test
    fun `invalid placeholder inside a branch`() {
        val parsed = TextParser.parse("{n, plural, other {{1x} #}}")
        val plural = parsed.nodes.single() as Plural
        assertEquals(listOf(Literal("{1x} "), PluralCount), plural.branches.single().children)
        assertEquals(listOf(TextProblem(Type.INVALID_PLACEHOLDER, 19, "{1x}")), parsed.problems)
    }

    /** Checks that placeholder names may contain dots and hyphens after the first character. */
    @Test
    fun `placeholder names with dots and hyphens`() {
        assertEquals(
            listOf(Placeholder("player.name"), Placeholder("_a-b9")),
            parseClean("{player.name}{_a-b9}"),
        )
        assertEquals(listOf(Type.INVALID_PLACEHOLDER), problemTypes("{.a}"))
    }

    /** Checks that problems are ordered by offset. */
    @Test
    fun `problems are ordered`() {
        assertEquals(
            listOf(
                TextProblem(Type.INVALID_PLACEHOLDER, 0, "{a b}"),
                TextProblem(Type.UNKNOWN_TAG, 6, "<foo>"),
                TextProblem(Type.UNCLOSED_TAG, 12, "<info>"),
            ),
            TextParser.validate("{a b} <foo> <info>"),
        )
    }

    /** Checks that a `}` outside a placeholder is literal and reported. */
    @Test
    fun `stray closing brace is literal`() {
        val parsed = TextParser.parse("a}b")
        assertEquals(listOf(Literal("a}b")), parsed.nodes)
        assertEquals(listOf(TextProblem(Type.STRAY_CLOSING_BRACE, 1, "}")), parsed.problems)
    }

    /** Checks that duplicate selectors are reported and the first branch wins. */
    @Test
    fun `duplicate selectors keep the first branch`() {
        val parsed = TextParser.parse("{n, plural, =1 {a} =1.0 {b} other {c} other {d}}")
        val plural = parsed.nodes.single() as Plural
        assertEquals(listOf(listOf(Literal("a")), listOf(Literal("c"))), plural.branches.map { it.children })
        assertEquals(
            listOf(
                TextProblem(Type.DUPLICATE_PLURAL_BRANCH, 19, "=1.0"),
                TextProblem(Type.DUPLICATE_PLURAL_BRANCH, 38, "other"),
            ),
            parsed.problems,
        )
    }

    /** Checks that a well-formed text validates without problems. */
    @Test
    fun `valid text has no problems`() {
        assertEquals(
            emptyList<TextProblem>(),
            TextParser.validate("<prefix/><success>{player}</success> hat {n, plural, one {<var>#</var> Coin} other {<var>#</var> Coins}} \\{x\\}"),
        )
    }

    /** Checks that the placeholder names include plural counts and names inside branches and tags. */
    @Test
    fun `placeholder names`() {
        assertEquals(
            setOf("player", "n", "item", "m"),
            TextParser.parse("<var>{player}</var> {n, plural, one {{item}} other {{m, plural, other {#}}}}").placeholderNames,
        )
    }
}
