package dev.slne.surf.core.core.client.tab.service

import dev.slne.surf.core.api.tab.placeholder.TabPlaceholder
import net.kyori.adventure.text.minimessage.MiniMessage

/**
 * The header and the footer of one language, analysed together.
 *
 * @param header the template shown above the player list
 * @param footer the template shown below the player list
 */
class TablistTemplates(val header: TablistTemplate, val footer: TablistTemplate) : TemplateDependencies {

    override val placeholders: Set<TabPlaceholder>
        get() = header.placeholders + footer.placeholders

    override fun uses(placeholder: TabPlaceholder): Boolean {
        return header.dependsOn(placeholder) || footer.dependsOn(placeholder)
    }

    override val rendersPerPlayer
        get() = header.rendersPerPlayer || footer.rendersPerPlayer

    override fun toString() = "TablistTemplates(header=$header, footer=$footer)"

    companion object {

        /**
         * Analyses [header] and [footer] with [miniMessage], recognising the placeholders [resolve]
         * knows.
         */
        fun analyze(
            header: String,
            footer: String,
            miniMessage: MiniMessage,
            resolve: (String) -> TabPlaceholder? = BuiltinPlaceholder::byTagName
        ) = TablistTemplates(
            TablistTemplate.analyze(header, miniMessage, resolve),
            TablistTemplate.analyze(footer, miniMessage, resolve)
        )
    }
}
