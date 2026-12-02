package dev.slne.surf.core.i18n.text

/**
 * A malformed part of a translation text.
 *
 * @property type what is wrong
 * @property offset the index of the first character of the malformed part in the text
 * @property source the malformed characters as written, for example `<foo>` or `{count`
 */
data class TextProblem(val type: Type, val offset: Int, val source: String) {

    /** The kinds of malformed input the parser recognises. */
    enum class Type {
        /** A tag whose name is not a known style, or `<prefix/>` written in another form. */
        UNKNOWN_TAG,

        /** An opening tag that is never closed, or is closed implicitly by an outer closing tag. */
        UNCLOSED_TAG,

        /** A closing tag without a matching open tag. */
        STRAY_CLOSING_TAG,

        /** A `{` that does not start a valid placeholder or plural choice; [source] runs to its matching `}`. */
        INVALID_PLACEHOLDER,

        /** A `}` outside a placeholder. */
        STRAY_CLOSING_BRACE,

        /** A plural choice without an `other` branch; it is kept as literal text like an invalid placeholder. */
        MISSING_PLURAL_OTHER,

        /** A plural branch whose selector already appeared earlier in the same choice. */
        DUPLICATE_PLURAL_BRANCH,
    }
}
