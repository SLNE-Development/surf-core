package dev.slne.surf.core.i18n.text

/**
 * Parses translation texts into [TextNode] trees.
 *
 * The format knows these constructs:
 *
 * - Colour tags `<primary>`, `<secondary>`, `<info>`, `<note>`, `<success>`, `<warning>`,
 *   `<error>`, `<key>`, `<var>`, `<spacer>` and `<dark>`, and decoration tags `<bold>`,
 *   `<italic>`, `<underlined>`, `<strikethrough>` and `<smallcaps>`, each closed by `</name>`
 *   (see [TextStyle]). Tags nest; the innermost colour tag decides the colour, decorations add
 *   up.
 * - The self-closing prefix tags `<prefix/>`, `<info-prefix/>`, `<success-prefix/>`,
 *   `<warning-prefix/>` and `<error-prefix/>` (see [PrefixKind]).
 * - Placeholders `{name}`, where a name is a letter or `_` followed by letters, digits, `_`,
 *   `.` or `-`.
 *   Whitespace around the name is allowed.
 * - Plural choices `{name, plural, one {# Coin} other {# Coins}}` with the selectors `zero`,
 *   `one`, `two`, `few`, `many`, `other` and exact matches such as `=0` or `=-1.5`. Inside a
 *   branch `#` stands for the count; branches may contain tags, placeholders and further
 *   plural choices, and a `#` refers to the innermost choice. Outside a branch `#` is literal.
 * - The escapes `\<`, `\{`, `\}` and `\\`. A backslash before any other character is literal.
 *
 * Parsing never fails. A `<` that does not form a tag is literal without a problem. Unknown
 * tags and stray closing tags stay literal, and unclosed tags end at the end of their
 * enclosing text or branch. A closing tag also closes every tag opened inside it. A malformed
 * placeholder or plural choice, including one without an `other` branch, stays literal as
 * written up to its matching `}`, or to the end of the text if the brace is never closed,
 * and is reported once. A `}` outside a placeholder is literal. Each of these, as well as
 * duplicate plural selectors, of which the first wins, is reported as a [TextProblem].
 */
object TextParser {

    /**
     * Parses a translation text.
     *
     * @param text the text to parse
     * @return the node tree and every problem found, ordered by offset
     */
    fun parse(text: String): ParsedText {
        val parser = Parser(text)
        val nodes = parser.parseContent(inBranch = false)
        return ParsedText(nodes, parser.problems.sortedBy { it.offset })
    }

    /**
     * Lists everything malformed in a translation text.
     *
     * @param text the text to check
     * @return the problems ordered by offset; empty if the text is well-formed
     */
    fun validate(text: String): List<TextProblem> = parse(text).problems
}

/** The pattern of an opening, closing or self-closing tag. */
private val TAG = Regex("""<(/?)([A-Za-z][A-Za-z0-9_-]*)(/?)>""")

/** The pattern of an exact plural selector without its `=`. */
private val EXACT_NUMBER = Regex("""-?[0-9]+(\.[0-9]+)?""")

/** The characters a backslash escapes. */
private const val ESCAPABLE = "<{}\\"

/**
 * A tag that has been opened and not yet closed while parsing.
 *
 * @property style the style the tag applies
 * @property offset the index of the tag's `<`
 * @property source the tag as written
 */
private class OpenTag(val style: TextStyle, val offset: Int, val source: String) {

    /** The nodes collected inside the tag so far. */
    val children = mutableListOf<TextNode>()
}

/**
 * A single-use cursor over one text.
 *
 * @property src the text being parsed
 */
private class Parser(private val src: String) {

    /** The index of the next character to read. */
    private var pos = 0

    /** The problems found so far, not necessarily in offset order. */
    val problems = mutableListOf<TextProblem>()

    /**
     * Parses content until the end of the text or, inside a plural branch, until the `}` that
     * ends the branch, leaving the cursor on that `}`.
     *
     * @param inBranch whether the content is a plural branch, which makes `}` end it and `#`
     *        a count
     * @return the parsed nodes, with unclosed tags closed
     */
    fun parseContent(inBranch: Boolean): List<TextNode> {
        val root = mutableListOf<TextNode>()
        val stack = ArrayDeque<OpenTag>()
        val buffer = StringBuilder()

        fun current(): MutableList<TextNode> = stack.lastOrNull()?.children ?: root

        fun flush() {
            if (buffer.isNotEmpty()) {
                current().add(TextNode.Literal(buffer.toString()))
                buffer.clear()
            }
        }

        fun closeTop() {
            flush()
            val tag = stack.removeLast()
            current().add(TextNode.Styled(tag.style, tag.children.toList()))
        }

        while (pos < src.length) {
            val c = src[pos]
            when {
                c == '\\' -> {
                    val next = src.getOrNull(pos + 1)
                    if (next != null && next in ESCAPABLE) {
                        buffer.append(next)
                        pos += 2
                    } else {
                        buffer.append(c)
                        pos++
                    }
                }

                c == '<' -> {
                    val match = TAG.matchAt(src, pos)
                    if (match == null) {
                        buffer.append(c)
                        pos++
                        continue
                    }
                    val start = pos
                    pos = match.range.last + 1
                    val closing = match.groupValues[1].isNotEmpty()
                    val name = match.groupValues[2]
                    val selfClosing = match.groupValues[3].isNotEmpty()
                    val style = TextStyle.ofTag(name)
                    when {
                        closing && selfClosing -> unknownTag(buffer, start, match.value)
                        selfClosing && PrefixKind.ofTag(name) != null -> {
                            flush()
                            current().add(TextNode.Prefix(PrefixKind.ofTag(name)!!))
                        }

                        selfClosing || style == null -> unknownTag(buffer, start, match.value)
                        !closing -> {
                            flush()
                            stack.addLast(OpenTag(style, start, match.value))
                        }

                        stack.none { it.style == style } -> {
                            problems += TextProblem(TextProblem.Type.STRAY_CLOSING_TAG, start, match.value)
                            buffer.append(match.value)
                        }

                        else -> {
                            while (stack.last().style != style) {
                                val inner = stack.last()
                                problems += TextProblem(TextProblem.Type.UNCLOSED_TAG, inner.offset, inner.source)
                                closeTop()
                            }
                            closeTop()
                        }
                    }
                }

                c == '{' -> {
                    val start = pos
                    val node = parsePlaceholder()
                    if (node == null) {
                        buffer.append(src, start, pos)
                    } else {
                        flush()
                        current().add(node)
                    }
                }

                c == '}' -> {
                    if (inBranch) break
                    problems += TextProblem(TextProblem.Type.STRAY_CLOSING_BRACE, pos, "}")
                    buffer.append(c)
                    pos++
                }

                c == '#' && inBranch -> {
                    flush()
                    current().add(TextNode.PluralCount)
                    pos++
                }

                else -> {
                    buffer.append(c)
                    pos++
                }
            }
        }

        flush()
        while (stack.isNotEmpty()) {
            val tag = stack.last()
            problems += TextProblem(TextProblem.Type.UNCLOSED_TAG, tag.offset, tag.source)
            closeTop()
        }
        return root
    }

    /**
     * Records an unknown tag and keeps it as literal text.
     *
     * @param buffer the pending literal text the tag is appended to
     * @param offset the index of the tag's `<`
     * @param source the tag as written
     */
    private fun unknownTag(buffer: StringBuilder, offset: Int, source: String) {
        problems += TextProblem(TextProblem.Type.UNKNOWN_TAG, offset, source)
        buffer.append(source)
    }

    /**
     * Parses a placeholder or plural choice starting at the `{` under the cursor.
     *
     * On success the cursor is moved past the closing `}`. On failure problems found inside
     * the attempt are discarded, one problem covering the whole malformed span is recorded and
     * the cursor is moved past the `}` matching the `{`, or to the end of the text if the brace
     * is never closed; the caller keeps that span as literal text.
     *
     * @return the parsed node, or `null` if the `{` does not start a valid placeholder
     */
    private fun parsePlaceholder(): TextNode? {
        val start = pos
        val problemCount = problems.size
        failure = TextProblem.Type.INVALID_PLACEHOLDER
        val node = tryParsePlaceholder()
        if (node == null) {
            while (problems.size > problemCount) problems.removeLast()
            val end = matchingBraceEnd(start)
            problems += TextProblem(failure, start, src.substring(start, end))
            failure = TextProblem.Type.INVALID_PLACEHOLDER
            pos = end
        }
        return node
    }

    /** The problem type reported when the current placeholder attempt fails. */
    private var failure = TextProblem.Type.INVALID_PLACEHOLDER

    /**
     * Finds the end of the brace span starting at a `{`.
     *
     * Nested braces are counted and escaped characters are skipped.
     *
     * @param start the index of the `{`
     * @return the index after the matching `}`, or the length of the text if it is never closed
     */
    private fun matchingBraceEnd(start: Int): Int {
        var depth = 0
        var i = start
        while (i < src.length) {
            when (src[i]) {
                '\\' -> if (src.getOrNull(i + 1)?.let { it in ESCAPABLE } == true) i++
                '{' -> depth++
                '}' -> if (--depth == 0) return i + 1
            }
            i++
        }
        return src.length
    }

    /**
     * Reads a placeholder or plural choice, moving the cursor freely.
     *
     * @return the parsed node, or `null` if the input is not a valid placeholder; a plural
     *         choice without an `other` branch sets [failure] to
     *         [TextProblem.Type.MISSING_PLURAL_OTHER]
     */
    private fun tryParsePlaceholder(): TextNode? {
        pos++
        skipWhitespace()
        val name = readName() ?: return null
        skipWhitespace()
        when (src.getOrNull(pos)) {
            '}' -> {
                pos++
                return TextNode.Placeholder(name)
            }

            ',' -> pos++
            else -> return null
        }
        skipWhitespace()
        if (readName() != "plural") return null
        skipWhitespace()
        if (src.getOrNull(pos) != ',') return null
        pos++

        val branches = mutableListOf<PluralBranch>()
        while (true) {
            skipWhitespace()
            when (src.getOrNull(pos)) {
                null -> return null
                '}' -> {
                    pos++
                    break
                }
            }
            val selectorOffset = pos
            val selector = readSelector() ?: return null
            val selectorSource = src.substring(selectorOffset, pos)
            skipWhitespace()
            if (src.getOrNull(pos) != '{') return null
            pos++
            val children = parseContent(inBranch = true)
            if (src.getOrNull(pos) != '}') return null
            pos++
            if (branches.any { it.selector == selector }) {
                problems += TextProblem(TextProblem.Type.DUPLICATE_PLURAL_BRANCH, selectorOffset, selectorSource)
            } else {
                branches += PluralBranch(selector, children)
            }
        }
        if (branches.none { it.selector == PluralSelector.Category(PluralSelector.OTHER) }) {
            failure = TextProblem.Type.MISSING_PLURAL_OTHER
            return null
        }
        return TextNode.Plural(name, branches)
    }

    /**
     * Reads a plural selector under the cursor.
     *
     * @return the selector, or `null` if the input is not a category name or `=number`
     */
    private fun readSelector(): PluralSelector? {
        if (src.getOrNull(pos) == '=') {
            val match = EXACT_NUMBER.matchAt(src, pos + 1) ?: return null
            pos = match.range.last + 1
            return PluralSelector.Exact(match.value.toBigDecimal().stripTrailingZeros())
        }
        val name = readName() ?: return null
        return if (name in PluralSelector.CATEGORIES) PluralSelector.Category(name) else null
    }

    /**
     * Reads a name under the cursor: a letter or `_` followed by letters, digits, `_`, `.`
     * or `-`.
     *
     * @return the name, or `null` if the cursor is not at the start of a name
     */
    private fun readName(): String? {
        val start = pos
        val first = src.getOrNull(pos) ?: return null
        if (!first.isAsciiLetter() && first != '_') return null
        pos++
        while (pos < src.length && (src[pos].isAsciiLetter() || src[pos] in '0'..'9' || src[pos] in "_.-")) pos++
        return src.substring(start, pos)
    }

    /** Moves the cursor past spaces, tabs and line breaks. */
    private fun skipWhitespace() {
        while (pos < src.length && src[pos] in " \t\r\n") pos++
    }

    /**
     * Returns whether the character is an ASCII letter.
     *
     * @receiver the character to check
     * @return `true` for `A`-`Z` and `a`-`z`
     */
    private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'
}
