package dev.slne.surf.core.core.client.command

import dev.slne.surf.api.core.messages.adventure.buildText
import net.kyori.adventure.text.Component

/**
 * What a command shared by every platform produced: a message for the sender, a failure that aborts
 * the command (the platform throws its command failure with [Failure.message]), or nothing.
 */
sealed interface CommandOutcome {
    data class Reply(val message: Component) : CommandOutcome

    /** Aborts the command with [message], which already carries its error prefix. */
    data class Failure(val message: Component) : CommandOutcome
    data object Silent : CommandOutcome
}

fun reply(message: Component): CommandOutcome = CommandOutcome.Reply(message)

/** A failure with [message] after the error prefix. */
fun failure(message: String): CommandOutcome = CommandOutcome.Failure(errorMessage(message))

/** A failure with [message] as it is, for example a translated text starting with `<error-prefix/>`. */
fun failure(message: Component): CommandOutcome = CommandOutcome.Failure(message)

/** [message] after the error prefix, in the error colour. */
fun errorMessage(message: String): Component = buildText {
    appendErrorPrefix()
    error(message)
}

/**
 * A neutral reply with the info prefix (command conventions §4), for results that are not an
 * error, such as "nothing found" or an empty list.
 */
fun notice(message: String): CommandOutcome = reply(noticeMessage(message))

/** The message of [notice]. */
fun noticeMessage(message: String): Component = buildText {
    appendInfoPrefix()
    info(message)
}
