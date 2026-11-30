package dev.slne.surf.core.core.common.error

import dev.slne.surf.api.core.messages.adventure.buildText
import net.kyori.adventure.text.Component

/**
 * The texts players see when something failed unexpectedly. German for now; phase C of the merge
 * plan moves them into the translations.
 */
object ErrorMessages {
    /** "Interner Fehler, Code ABCD1234": the answer of a command that failed unexpectedly. */
    fun internalError(code: String): Component = buildText {
        appendErrorPrefix()
        error("Interner Fehler, Code ")
        variableValue(code)
        hoverEvent(buildText { info("Nenne diesen Code dem Team, damit es den Fehler findet.") })
    }

    /** The same text without formatting, for a command failure message. */
    fun internalErrorText(code: String): String = "Interner Fehler, Code $code"
}
