package dev.slne.surf.core.minestom.command

import dev.slne.surf.api.minestom.command.CommandAPI
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.argument.CustomArgument
import dev.slne.surf.api.minestom.command.argument.IntegerArgument
import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.anyExecutorSuspend as surfAnyExecutorSuspend
import dev.slne.surf.api.minestom.command.dsl.playerExecutorSuspend as surfPlayerExecutorSuspend
import dev.slne.surf.api.minestom.command.executor.CommandArguments
import dev.slne.surf.api.minestom.command.executor.CommandExecutable
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.api.minestom.coroutine.minestomAsyncScope
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.core.client.command.CommandHelp
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.INTERACTIVE_RPC_TIMEOUT
import dev.slne.surf.core.core.client.command.Toggle
import dev.slne.surf.core.core.client.command.runServiceAction
import dev.slne.surf.core.core.client.command.errorMessage
import dev.slne.surf.core.core.client.command.runReportedCommand
import dev.slne.surf.core.core.client.command.runServiceCall
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.command.serviceUnavailableMessage
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.monitoring.error.ErrorPlayer
import dev.slne.surf.api.minestom.command.exception.CommandSyntaxException
import java.time.Duration
import kotlin.time.Duration as KotlinDuration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.event.ClickEvent
import net.minestom.server.command.CommandSender
import net.minestom.server.entity.Player

/**
 * Aborts the running command and shows [message] to its sender as an error.
 */
fun failCommand(message: String): Nothing = failCommand(errorMessage(message))

/**
 * Aborts the running command and shows [message], which carries its own prefix, to its sender.
 */
fun failCommand(message: Component): Nothing = CommandAPI.failWithMessage(message)

/**
 * Runs [block], which calls the microservice, waiting at most [timeout] (no limit when `null`); if
 * the microservice cannot be reached the command fails with [CommandMessages.SERVICE_UNAVAILABLE_KEY]
 * in the sender's [language].
 */
suspend fun <T> serviceCall(
    timeout: KotlinDuration? = INTERACTIVE_RPC_TIMEOUT,
    language: () -> String = { Languages.FALLBACK },
    block: suspend CoroutineScope.() -> T,
): T = runServiceCall(timeout, { failCommand(serviceUnavailableMessage(language())) }, block)

/**
 * surf-api's `anyExecutorSuspend` with the executor run as a [serviceCall]: every suspending
 * command of surf-core reports an unreachable microservice the same way, after [timeout].
 */
fun <SELF : CommandExecutable<SELF>> SELF.anyExecutorSuspend(
    timeout: KotlinDuration? = INTERACTIVE_RPC_TIMEOUT,
    executor: suspend CoroutineScope.(CommandSender, CommandArguments) -> Unit,
): SELF = surfAnyExecutorSuspend { sender, arguments ->
    reportedCommand(sender, arguments) { serviceCall(timeout, sender::language) { executor(sender, arguments) } }
}

/**
 * surf-api's `playerExecutorSuspend` with the executor run as a [serviceCall], see
 * [anyExecutorSuspend].
 */
fun <SELF : CommandExecutable<SELF>> SELF.playerExecutorSuspend(
    timeout: KotlinDuration? = INTERACTIVE_RPC_TIMEOUT,
    executor: suspend CoroutineScope.(Player, CommandArguments) -> Unit,
): SELF = surfPlayerExecutorSuspend { player, arguments ->
    reportedCommand(player, arguments) { serviceCall(timeout, player::language) { executor(player, arguments) } }
}

/**
 * Runs a command executor; an unexpected exception is reported and answered with
 * "Interner Fehler, Code …" (see [runReportedCommand]).
 *
 * The report carries the command's [arguments] as typed, like on Paper and Velocity. Minestom's
 * arguments do not include the command label (Paper's and Velocity's `fullInput()` does), so the
 * report shows the arguments only; without [arguments] it has no command text at all.
 */
suspend fun <T> reportedCommand(sender: CommandSender, arguments: CommandArguments? = null, block: suspend () -> T): T =
    runReportedCommand(
        player = (sender as? Player)?.let { ErrorPlayer(it.uuid, it.username) },
        command = arguments?.let { runCatching { it.rawArguments().joinToString(" ") }.getOrNull() },
        isExpected = { it is CommandSyntaxException },
        language = sender::language,
        fail = { failCommand(it) },
        block = block,
    )

/**
 * Hands the [outcome] of a shared command to this sender: a reply is sent, a failure aborts the
 * command.
 */
fun CommandSender.reply(outcome: CommandOutcome) {
    when (outcome) {
        is CommandOutcome.Reply -> sendMessage(outcome.message)
        is CommandOutcome.Failure -> failCommand(outcome.message)
        CommandOutcome.Silent -> Unit
    }
}

/**
 * Shows [help] when the command is run without arguments.
 */
fun CommandAPICommand.helpExecutor(help: CommandHelp): CommandAPICommand = apply {
    anyExecutor { sender, _ -> sender.sendMessage(help.render(sender.language()) { sender.hasPermission(it) }) }
}

/**
 * A click event that launches [onClick] when a player clicks it within [lifetime].
 */
fun playerClickEvent(
    lifetime: Duration = ClickCallback.DEFAULT_LIFETIME,
    onClick: suspend CoroutineScope.(Player) -> Unit
): ClickEvent<*> = ClickEvent.callback(
    ClickCallback.widen({ clicked ->
        minestomAsyncScope.launch { runServiceAction(clicked) { onClick(clicked) } }
    }, Player::class.java)
) { it.lifetime(lifetime) }


/**
 * The `[on|off]` argument, see [Toggle].
 */
class ToggleArgument(nodeName: String) : CustomArgument<Boolean, String>(StringArgument(nodeName), { info ->
    Toggle.parse(info.currentInput) ?: failCommand(info.sender.translate(Toggle.INVALID_KEY))
}) {
    init {
        replaceSuggestions(ArgumentSuggestions.strings(Toggle.suggestions))
    }
}

fun CommandAPICommand.toggleArgument(nodeName: String, optional: Boolean = false): CommandAPICommand =
    withArguments(ToggleArgument(nodeName).setOptional(optional = optional))

/** The node name of every page argument. */
const val PAGE_ARGUMENT = "page"

/** The optional `[page]` argument of every list. */
fun CommandAPICommand.pageArgument(): CommandAPICommand =
    withArguments(IntegerArgument(PAGE_ARGUMENT, min = 1).setOptional(optional = true))

/** The page the sender asked for, the first one by default. */
val CommandArguments.page: Int get() = getOptional<Int>(PAGE_ARGUMENT) ?: 1
