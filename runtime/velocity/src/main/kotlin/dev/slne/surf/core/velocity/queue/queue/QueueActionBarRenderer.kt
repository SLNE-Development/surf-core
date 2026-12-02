package dev.slne.surf.core.velocity.queue.queue

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.text
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.Style

class QueueActionBarRenderer(private val serverName: String) {

    companion object {
        private val SPINNER = arrayOf("∙∙∙", "●∙∙", "∙ ●∙", "∙∙ ●", "∙∙∙")
        private val SPINNER_REVERSED = SPINNER.reversedArray()

        val FRAME_COUNT = SPINNER.size

        private val SPACE = Component.space()
        private val SEPARATOR = text("|", Colors.SPACER)

        private val POSITION_STYLE: Style = Style.style(Colors.VARIABLE_VALUE)

        private val SPINNER_HEAD = Array(FRAME_COUNT) { text(SPINNER_REVERSED[it], Colors.SPACER) }
        private val SPINNER_TAIL = Array(FRAME_COUNT) { text(SPINNER[it], Colors.SPACER) }
    }

    /** `<spinnerHead> <serverName> | `  */
    private val prefixes: Array<List<Component>>

    /** ` <spinnerTail>` */
    private val suffixes: Array<List<Component>>

    init {
        val serverNameComponent = text(serverName, Colors.VARIABLE_VALUE)

        prefixes = Array(FRAME_COUNT) { frame ->
            listOf(SPINNER_HEAD[frame], SPACE, serverNameComponent, SPACE, SEPARATOR, SPACE)
        }
        suffixes = Array(FRAME_COUNT) { frame ->
            listOf(SPACE, SPINNER_TAIL[frame])
        }
    }

    /** The action bar of a paused queue in [language] (`queue.action-bar.paused`). */
    fun paused(language: String): Component =
        SurfTranslations.translate(language, "queue.action-bar.paused", "server" to serverName)

    fun running(frame: Int, positionText: String): Component = Component.text()
        .append(prefixes[frame])
        .append(Component.text(positionText, POSITION_STYLE))
        .append(suffixes[frame])
        .build()
}
