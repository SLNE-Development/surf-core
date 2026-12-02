package dev.slne.surf.core.i18n.text

import com.ibm.icu.text.NumberFormat
import com.ibm.icu.text.PluralRules
import com.ibm.icu.util.ULocale
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import java.math.BigDecimal
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ComponentLike
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration

/**
 * Renders parsed translation texts to Adventure components that look exactly like the texts built
 * with the surf-api component builder.
 *
 * Each colour tag maps to the colour of the builder function of the same name: `primary`,
 * `secondary`, `info`, `note`, `success`, `warning`, `error`, `variableKey` for `<key>`,
 * `variableValue` for `<var>`, `spacer` and `darkSpacer` for `<dark>`. Text outside every colour
 * tag has no colour. `<bold>`, `<italic>`, `<underlined>` and `<strikethrough>` add the decoration,
 * `<smallcaps>` writes the text with surf-api's `toSmallCaps()`. The prefix tags append
 * [Colors.PREFIX], [Colors.INFO_PREFIX], [Colors.SUCCESS_PREFIX], [Colors.WARNING_PREFIX] and
 * [Colors.ERROR_PREFIX]. Adjacent text of the same style is merged into one child component.
 *
 * Placeholder values are handled by type: a [ComponentLike] is appended unchanged and without
 * the surrounding style, a [Number] is formatted for the locale, and anything else is inserted
 * as the plain text of its `toString()`. Inserted text is never parsed. A placeholder without
 * a value, or whose value is `null`, renders as `{name}`.
 *
 * A plural choice picks the first exact match numerically equal to the count, then the branch
 * of the count's CLDR category for the locale, then `other`; `#` renders the count formatted for
 * the locale. A count that is not a [Number] is parsed from its text. A choice whose count is
 * missing or not numeric, or that has no usable branch, renders as `{name}`.
 *
 * Instances are thread-safe.
 */
class TextRenderer {

    /** The plural rules already loaded, by locale. */
    private val pluralRules = ConcurrentHashMap<ULocale, PluralRules>()

    /**
     * Renders a parsed text.
     *
     * @param text the parsed text
     * @param locale the locale whose plural rules and number format are used
     * @param placeholders the placeholder values by name
     * @return the rendered component
     */
    fun render(text: ParsedText, locale: ULocale, placeholders: Map<String, Any?>): Component {
        val context = RenderContext(locale, placeholders, pluralRules.computeIfAbsent(locale, PluralRules::forLocale))
        val segments = mutableListOf<Segment>()
        context.collect(text.nodes, span = Span.NONE, count = null, into = segments)
        return buildText {
            for (segment in merge(segments)) appendSegment(segment)
        }
    }

    /**
     * Appends one segment.
     *
     * @receiver the builder to append to
     * @param segment the segment to append
     */
    private fun SurfComponentBuilder.appendSegment(segment: Segment) {
        when (segment) {
            is Segment.Prefix -> append(segment.kind.component())
            is Segment.Insert -> append(segment.component)
            is Segment.Text -> {
                val span = segment.span
                val content = if (span.smallCaps) segment.text.toSmallCaps() else segment.text
                text(content, span.color?.color(), *span.decorations.toTypedArray())
            }
        }
    }

    /**
     * Joins adjacent text segments of the same style and drops empty text.
     *
     * @param segments the segments in output order
     * @return the merged segments
     */
    private fun merge(segments: List<Segment>): List<Segment> {
        val merged = mutableListOf<Segment>()
        for (segment in segments) {
            if (segment is Segment.Text && segment.text.isEmpty()) continue
            val last = merged.lastOrNull()
            if (segment is Segment.Text && last is Segment.Text && last.span == segment.span) {
                merged[merged.lastIndex] = Segment.Text(last.text + segment.text, segment.span)
            } else {
                merged += segment
            }
        }
        return merged
    }
}

/**
 * The surf-api colour of a colour style.
 *
 * @receiver a style of kind [TextStyle.Kind.COLOR]
 * @return its colour
 */
private fun TextStyle.color(): TextColor = when (this) {
    TextStyle.PRIMARY -> Colors.PRIMARY
    TextStyle.SECONDARY -> Colors.SECONDARY
    TextStyle.INFO -> Colors.INFO
    TextStyle.NOTE -> Colors.NOTE
    TextStyle.SUCCESS -> Colors.SUCCESS
    TextStyle.WARNING -> Colors.WARNING
    TextStyle.ERROR -> Colors.ERROR
    TextStyle.KEY -> Colors.VARIABLE_KEY
    TextStyle.VAR -> Colors.VARIABLE_VALUE
    TextStyle.SPACER -> Colors.SPACER
    TextStyle.DARK -> Colors.DARK_SPACER
    else -> error("$this is not a colour")
}

/**
 * The surf-api prefix component of a prefix kind.
 *
 * @receiver the prefix kind
 * @return the prefix
 */
private fun PrefixKind.component(): Component = when (this) {
    PrefixKind.DEFAULT -> Colors.PREFIX
    PrefixKind.INFO -> Colors.INFO_PREFIX
    PrefixKind.SUCCESS -> Colors.SUCCESS_PREFIX
    PrefixKind.WARNING -> Colors.WARNING_PREFIX
    PrefixKind.ERROR -> Colors.ERROR_PREFIX
}

/**
 * The combined style of the tags around a piece of text.
 *
 * @property color the innermost colour style, or `null` for no colour
 * @property decorations the decorations of every decoration tag around the text, in tag order
 * @property smallCaps whether a `<smallcaps>` tag is around the text
 */
private data class Span(
    val color: TextStyle?,
    val decorations: List<TextDecoration>,
    val smallCaps: Boolean,
) {

    /**
     * Returns this span inside one more tag.
     *
     * @param style the style of the tag
     * @return the combined span
     */
    fun with(style: TextStyle): Span = when (style) {
        TextStyle.BOLD -> withDecoration(TextDecoration.BOLD)
        TextStyle.ITALIC -> withDecoration(TextDecoration.ITALIC)
        TextStyle.UNDERLINED -> withDecoration(TextDecoration.UNDERLINED)
        TextStyle.STRIKETHROUGH -> withDecoration(TextDecoration.STRIKETHROUGH)
        TextStyle.SMALL_CAPS -> copy(smallCaps = true)
        else -> copy(color = style)
    }

    private fun withDecoration(decoration: TextDecoration): Span =
        if (decoration in decorations) this else copy(decorations = decorations + decoration)

    companion object {
        /** No tag around the text. */
        val NONE = Span(color = null, decorations = emptyList(), smallCaps = false)
    }
}

/** A piece of rendered output before it is appended to the builder. */
private sealed interface Segment {

    /**
     * Text in one style.
     *
     * @property text the characters
     * @property span the style
     */
    data class Text(val text: String, val span: Span) : Segment

    /**
     * A component placeholder value appended unchanged.
     *
     * @property component the value
     */
    data class Insert(val component: Component) : Segment

    /**
     * A message prefix.
     *
     * @property kind which prefix
     */
    data class Prefix(val kind: PrefixKind) : Segment
}

/**
 * The count a `#` renders, as chosen by the innermost plural choice.
 *
 * @property text the count formatted for the locale, or its raw text if it is not a number
 */
private class Count(val text: String)

/**
 * Locale and values of one render call.
 *
 * @property locale the locale numbers are formatted for
 * @property placeholders the placeholder values by name
 * @property rules the plural rules of the locale
 */
private class RenderContext(
    private val locale: ULocale,
    private val placeholders: Map<String, Any?>,
    private val rules: PluralRules,
) {

    /** The number format of the locale, created on first use. */
    private val numberFormat: NumberFormat by lazy(LazyThreadSafetyMode.NONE) { NumberFormat.getInstance(locale) }

    /**
     * Turns nodes into segments.
     *
     * @param nodes the nodes to render
     * @param span the combined style around the nodes
     * @param count the count of the innermost plural choice around the nodes, or `null` outside
     *        every choice
     * @param into the list the segments are appended to
     */
    fun collect(nodes: List<TextNode>, span: Span, count: Count?, into: MutableList<Segment>) {
        for (node in nodes) {
            when (node) {
                is TextNode.Literal -> into += Segment.Text(node.text, span)
                is TextNode.Styled -> collect(node.children, span.with(node.style), count, into)
                is TextNode.Prefix -> into += Segment.Prefix(node.kind)
                TextNode.PluralCount -> into += Segment.Text(count?.text ?: "#", span)
                is TextNode.Placeholder -> into += value(node.name, span)
                is TextNode.Plural -> plural(node, span, into)
            }
        }
    }

    /**
     * Renders the value of a placeholder.
     *
     * @param name the placeholder name
     * @param span the style around the placeholder
     * @return the segment for the value, or `{name}` as text if there is no value
     */
    private fun value(name: String, span: Span): Segment = when (val value = placeholders[name]) {
        null -> Segment.Text("{$name}", span)
        is ComponentLike -> Segment.Insert(value.asComponent())
        is Number -> Segment.Text(numberFormat.format(value), span)
        else -> Segment.Text(value.toString(), span)
    }

    /**
     * Renders the chosen branch of a plural choice.
     *
     * @param node the plural choice
     * @param span the style around the choice
     * @param into the list the segments are appended to
     */
    private fun plural(node: TextNode.Plural, span: Span, into: MutableList<Segment>) {
        val number = when (val value = placeholders[node.name]) {
            null -> null
            is BigDecimal -> value
            is Number -> value.toString().toBigDecimalOrNull()
            else -> value.toString().trim().toBigDecimalOrNull()
        }
        if (number == null) {
            into += Segment.Text("{${node.name}}", span)
            return
        }
        val category = PluralSelector.Category(rules.select(number.toDouble()))
        val other = PluralSelector.Category(PluralSelector.OTHER)
        val branch = node.branches.firstOrNull {
            it.selector is PluralSelector.Exact && it.selector.value.compareTo(number) == 0
        } ?: node.branches.firstOrNull { it.selector == category }
            ?: node.branches.firstOrNull { it.selector == other }
        if (branch == null) {
            into += Segment.Text("{${node.name}}", span)
            return
        }
        collect(branch.children, span, Count(numberFormat.format(number)), into)
    }
}
