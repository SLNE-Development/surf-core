package dev.slne.surf.core.core.client.command

import dev.slne.surf.core.core.client.error.ErrorMessages
import dev.slne.surf.core.core.common.error.Capture
import dev.slne.surf.core.core.common.error.ErrorDetails
import dev.slne.surf.core.core.common.error.ErrorPlayer
import dev.slne.surf.core.core.common.error.SurfErrorReporter
import dev.slne.surf.core.i18n.Languages
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.CancellationException
import net.kyori.adventure.text.Component

private val log = Logger.getLogger("surf-core-commands")

/**
 * Runs a surf-core command executor; an unexpected exception is reported and turned into
 * "Interner Fehler, Code ABCD1234" for the sender instead of the platform's generic error text.
 *
 * @param player the sender, when it is a player
 * @param command the command line, for the `command` tag
 * @param isExpected whether a failure is part of the command's normal flow (the platform's
 * command failure exceptions, e.g. CommandAPI's `WrapperCommandSyntaxException`); these pass
 * through unchanged
 * @param language the sender's language (`Audience.language()`), asked only on a failure
 * @param fail aborts the command with the given message (the platform's `failCommand(Component)`)
 */
suspend fun <T> runReportedCommand(
    player: ErrorPlayer?,
    command: String?,
    isExpected: (Throwable) -> Boolean,
    language: () -> String,
    fail: (Component) -> Nothing,
    block: suspend () -> T,
): T {
    val failure = try {
        return block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: VirtualMachineError) {
        throw e
    } catch (e: Throwable) {
        if (isExpected(e)) throw e
        e
    }

    val code = SurfErrorReporter.report(
        failure,
        Capture.COMMAND,
        ErrorDetails(
            player = player,
            message = command?.let { "Command failed: $it" },
            tags = command?.let { mapOf("command" to it.take(200)) }.orEmpty(),
        ),
    )
    log.log(Level.SEVERE, "Command '${command.orEmpty()}' failed unexpectedly (code $code)", failure)
    val language = runCatching(language).getOrDefault(Languages.FALLBACK)
    fail(ErrorMessages.internalError(language, code))
}
