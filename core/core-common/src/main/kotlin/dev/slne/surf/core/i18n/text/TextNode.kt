package dev.slne.surf.core.i18n.text

import java.math.BigDecimal

/** A node of a parsed translation text. */
sealed interface TextNode {

    /**
     * Text that is rendered exactly as given, with escapes already resolved.
     *
     * @property text the literal characters
     */
    data class Literal(val text: String) : TextNode

    /**
     * A span whose content is rendered with one style.
     *
     * Nested colour spans override the colour of the spans around them; decorations and small
     * caps add up.
     *
     * @property style the style applied to the content
     * @property children the nodes inside the span
     */
    data class Styled(val style: TextStyle, val children: List<TextNode>) : TextNode

    /**
     * A message prefix written as a self-closing tag, for example `<prefix/>` or
     * `<error-prefix/>`.
     *
     * @property kind which surf-api prefix is appended
     */
    data class Prefix(val kind: PrefixKind) : TextNode

    /**
     * A named placeholder written as `{name}`.
     *
     * @property name the name the value is looked up by
     */
    data class Placeholder(val name: String) : TextNode

    /**
     * A plural choice written as `{name, plural, one {...} other {...}}`.
     *
     * @property name the name of the placeholder holding the count
     * @property branches the branches in source order, without duplicate selectors
     */
    data class Plural(val name: String, val branches: List<PluralBranch>) : TextNode

    /** The `#` inside a plural branch, rendered as the count formatted for the locale. */
    data object PluralCount : TextNode
}

/**
 * One branch of a plural choice.
 *
 * @property selector the condition under which the branch is chosen
 * @property children the nodes rendered when the branch is chosen
 */
data class PluralBranch(val selector: PluralSelector, val children: List<TextNode>)

/** The condition under which a plural branch is chosen. */
sealed interface PluralSelector {

    /**
     * Matches a count numerically equal to [value], written as `=value`.
     *
     * @property value the exact count
     */
    data class Exact(val value: BigDecimal) : PluralSelector

    /**
     * Matches counts of a CLDR plural category, written as the category name.
     *
     * @property category one of [CATEGORIES]
     */
    data class Category(val category: String) : PluralSelector

    /** Holds the plural category names a selector may use. */
    companion object {

        /** The CLDR plural categories, in CLDR order. */
        val CATEGORIES: List<String> = listOf("zero", "one", "two", "few", "many", "other")

        /** The category every plural choice must provide. */
        const val OTHER: String = "other"
    }
}

/**
 * A style a translation text can apply to a span, with the tag name that selects it.
 *
 * The colours are the ones of the surf-api message builder (`primary(...)`, `variableValue(...)`,
 * …), so translated texts look exactly like the texts built in code.
 *
 * @property tag the name used in `<tag>` and `</tag>`
 * @property kind whether the style sets the colour or adds a decoration
 */
enum class TextStyle(val tag: String, val kind: Kind) {
    /** The primary colour. */
    PRIMARY("primary", Kind.COLOR),

    /** The secondary colour. */
    SECONDARY("secondary", Kind.COLOR),

    /** The info colour. */
    INFO("info", Kind.COLOR),

    /** The note colour. */
    NOTE("note", Kind.COLOR),

    /** The success colour. */
    SUCCESS("success", Kind.COLOR),

    /** The warning colour. */
    WARNING("warning", Kind.COLOR),

    /** The error colour. */
    ERROR("error", Kind.COLOR),

    /** The variable key colour. */
    KEY("key", Kind.COLOR),

    /** The variable value colour. */
    VAR("var", Kind.COLOR),

    /** The spacer colour. */
    SPACER("spacer", Kind.COLOR),

    /** The dark spacer colour. */
    DARK("dark", Kind.COLOR),

    /** Bold text. */
    BOLD("bold", Kind.DECORATION),

    /** Italic text. */
    ITALIC("italic", Kind.DECORATION),

    /** Underlined text. */
    UNDERLINED("underlined", Kind.DECORATION),

    /** Struck-through text. */
    STRIKETHROUGH("strikethrough", Kind.DECORATION),

    /** Text written in small capital letters (surf-api's `toSmallCaps()`). */
    SMALL_CAPS("smallcaps", Kind.DECORATION);

    /** What a style changes. */
    enum class Kind {
        /** Sets the colour; the innermost colour wins. */
        COLOR,

        /** Adds a decoration on top of the colour; decorations of nested spans add up. */
        DECORATION,
    }

    /** Looks styles up by tag name. */
    companion object {
        private val byTag = entries.associateBy { it.tag }

        /**
         * Returns the style selected by a tag name.
         *
         * @param tag the tag name, case-sensitive
         * @return the style, or `null` if no style uses that name
         */
        fun ofTag(tag: String): TextStyle? = byTag[tag]
    }
}

/**
 * The prefixes a text can start a line with, written as self-closing tags. They are surf-api's
 * prefixes (`appendPrefix()`, `appendInfoPrefix()`, …), see `docs/command-conventions.md` §4.
 *
 * @property tag the name used in `<tag/>`
 */
enum class PrefixKind(val tag: String) {
    /** The neutral prefix in the primary colour. */
    DEFAULT("prefix"),

    /** The prefix of neutral information. */
    INFO("info-prefix"),

    /** The prefix of a success. */
    SUCCESS("success-prefix"),

    /** The prefix of a warning or a question before something destructive. */
    WARNING("warning-prefix"),

    /** The prefix of a failure. */
    ERROR("error-prefix");

    /** Looks prefixes up by tag name. */
    companion object {
        private val byTag = entries.associateBy { it.tag }

        /**
         * Returns the prefix selected by a tag name.
         *
         * @param tag the tag name, case-sensitive
         * @return the prefix, or `null` if no prefix uses that name
         */
        fun ofTag(tag: String): PrefixKind? = byTag[tag]
    }
}

/**
 * The result of parsing a translation text.
 *
 * Parsing always succeeds; malformed parts are kept as literal text and reported in
 * [problems].
 *
 * @property nodes the top-level nodes
 * @property problems everything that was malformed, in source order
 */
data class ParsedText(val nodes: List<TextNode>, val problems: List<TextProblem>) {

    /**
     * The names of every placeholder and plural count the text uses, including those inside
     * plural branches.
     */
    val placeholderNames: Set<String> by lazy { buildSet { collectNames(nodes) } }

    private fun MutableSet<String>.collectNames(nodes: List<TextNode>) {
        for (node in nodes) {
            when (node) {
                is TextNode.Placeholder -> add(node.name)
                is TextNode.Plural -> {
                    add(node.name)
                    node.branches.forEach { collectNames(it.children) }
                }

                is TextNode.Styled -> collectNames(node.children)
                else -> Unit
            }
        }
    }
}
