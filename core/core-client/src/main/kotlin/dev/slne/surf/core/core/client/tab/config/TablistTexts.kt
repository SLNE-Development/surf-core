package dev.slne.surf.core.core.client.tab.config

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.text.PluralSelector
import dev.slne.surf.core.i18n.text.PrefixKind
import dev.slne.surf.core.i18n.text.TextNode
import dev.slne.surf.core.i18n.text.TextParser
import dev.slne.surf.core.i18n.text.TextStyle

/**
 * Where the header and the footer of one language come from.
 *
 * @property text the text as it was written
 * @property translated whether [text] is a translation (docs/translations.md) rather than a
 * MiniMessage template of the config
 */
internal data class TablistSource(val text: String, val translated: Boolean) {
    /** The MiniMessage template the tablist renders. */
    fun toTemplate(): String = if (translated) TablistTexts.toMiniMessage(text) else text
}

/**
 * The translated header and footer (`i18n/tab/<language>.yml`).
 */
internal object TablistTexts {
    const val HEADER = "tab.header"
    const val FOOTER = "tab.footer"

    /** The header and footer 3.0 to 3.3 shipped as config defaults; as a config value they mean "not set". */
    private val FORMER_DEFAULTS = setOf(
        "<br><#6EA6D9>                        CASTCRAFTER                        <br><#6EA6D9>COMMUNITY SERVER<br><br><#59CCF2><date><gray> - <#59CCF2><time> <gray><> <#59CCF2><players_online><gray> / <#59CCF2><players_max><br><br>",
        "<br><#59CCF2>Du befindest dich auf <#f9c353><server><br><#6EA6D9>ᴄᴀѕᴛᴄʀᴀꜰᴛᴇʀ.ᴅᴇ<br>",
    )

    /** [configured] if the config sets it, otherwise the text of [key] in [language]. */
    fun source(configured: String, key: String, language: String): TablistSource =
        if (configured.isBlank() || configured in FORMER_DEFAULTS) {
            TablistSource(SurfTranslations.translator.raw(key, language), translated = true)
        } else {
            TablistSource(configured, translated = false)
        }

    /**
     * The translation [text] as a MiniMessage template: `{time}` becomes `<time>`, line breaks
     * (also typed as `\n`, since a command cannot contain one) become `<br>`. Hex colours such as
     * `<#59CCF2>` and tags with arguments are plain text to the translation format and reach
     * MiniMessage unchanged; other MiniMessage tags do when written as `\<tag>`.
     */
    fun toMiniMessage(text: String): String = buildString { appendNodes(TextParser.parse(text).nodes) }

    private fun StringBuilder.appendNodes(nodes: List<TextNode>) {
        for (node in nodes) {
            when (node) {
                is TextNode.Literal -> append(node.text.replace("\\n", "<br>").replace("\n", "<br>"))
                is TextNode.Placeholder -> append("<${node.name}>")
                is TextNode.Prefix -> append(node.kind.miniMessageTag())
                is TextNode.Styled -> {
                    val tag = node.style.miniMessageTag()
                    append("<$tag>")
                    appendNodes(node.children)
                    append("</$tag>")
                }

                // The counts are components here, so no branch can be chosen.
                is TextNode.Plural -> appendNodes(
                    node.branches.first { it.selector == PluralSelector.Category(PluralSelector.OTHER) }.children
                        .map { if (it == TextNode.PluralCount) TextNode.Placeholder(node.name) else it }
                )

                TextNode.PluralCount -> append("#")
            }
        }
    }

    /** The tag of surf-api's `miniMessage` with the same look. */
    private fun TextStyle.miniMessageTag() = when (this) {
        TextStyle.KEY -> "variable_key"
        TextStyle.VAR -> "variable_value"
        TextStyle.DARK -> "dark_spacer"
        TextStyle.SMALL_CAPS -> "small"
        else -> tag
    }

    private fun PrefixKind.miniMessageTag() = when (this) {
        PrefixKind.DEFAULT -> "<prefix>"
        PrefixKind.INFO -> "<prefix:info>"
        PrefixKind.SUCCESS -> "<prefix:success>"
        PrefixKind.WARNING -> "<prefix:warning>"
        PrefixKind.ERROR -> "<prefix:error>"
    }
}
