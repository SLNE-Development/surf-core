package dev.slne.surf.core.paper.command

import dev.slne.surf.core.paper.coroutine.launchIo
import com.github.shynixn.mccoroutine.folia.scope
import dev.jorel.commandapi.BukkitExecutable
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandAPIPaper
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.IntegerArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.paper.command.executors.anyExecutorSuspend as surfAnyExecutorSuspend
import dev.slne.surf.api.paper.command.executors.playerExecutorSuspend as surfPlayerExecutorSuspend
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
import io.papermc.paper.command.brigadier.MessageComponentSerializer
import com.mojang.brigadier.exceptions.CommandSyntaxException
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException
import net.kyori.adventure.text.Component
import dev.slne.surf.core.paper.plugin
import java.time.Duration
import kotlin.time.Duration as KotlinDuration
import kotlinx.coroutines.CoroutineScope
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

/**
 * Aborts the running command and shows [message] to its sender as an error.
 */
fun failCommand(message: String): Nothing = failCommand(errorMessage(message))

/**
 * Aborts the running command and shows [message], which carries its own prefix, to its sender.
 */
fun failCommand(message: Component): Nothing =
    throw CommandAPIPaper.failWithAdventureComponent(message)

/**
 * The exception a synchronous [CustomArgument] parser throws to reject its input with [message],
 * shown to the sender as an error. [failCommand] must not be used there: CommandAPI only turns a
 * [CustomArgument.CustomArgumentException] into a proper message, anything else ends up as the raw
 * "Error in executing command …".
 */
fun argumentError(message: String): CustomArgument.CustomArgumentException =
    CustomArgument.CustomArgumentException.fromAdventureComponent(buildText {
        appendErrorPrefix()
        error(message)
    })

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
fun BukkitExecutable<*>.anyExecutorSuspend(
    timeout: KotlinDuration? = INTERACTIVE_RPC_TIMEOUT,
    executor: suspend CoroutineScope.(CommandSender, CommandArguments) -> Unit,
) = surfAnyExecutorSuspend({ plugin.scope }) { sender, arguments ->
    keepingFailureMessage(sender) {
        reportedCommand(sender, arguments) { serviceCall(timeout, sender::language) { executor(sender, arguments) } }
    }
}

/**
 * surf-api's `playerExecutorSuspend` with the executor run as a [serviceCall], see
 * [anyExecutorSuspend].
 */
fun BukkitExecutable<*>.playerExecutorSuspend(
    timeout: KotlinDuration? = INTERACTIVE_RPC_TIMEOUT,
    executor: suspend CoroutineScope.(Player, CommandArguments) -> Unit,
) = surfPlayerExecutorSuspend({ plugin.scope }) { player, arguments ->
    keepingFailureMessage(player) {
        reportedCommand(player, arguments) { serviceCall(timeout, player::language) { executor(player, arguments) } }
    }
}

/**
 * Sends the message of a [failCommand] thrown by a suspending executor as it was built. surf-api
 * would only send its plain text in the error colour, without the prefix and the colours of the
 * placeholders.
 */
private suspend fun keepingFailureMessage(sender: CommandSender, block: suspend () -> Unit) {
    try {
        block()
    } catch (e: WrapperCommandSyntaxException) {
        sender.sendMessage(MessageComponentSerializer.message().deserialize(e.rawMessage))
    }
}

/**
 * Runs a command executor; an unexpected exception is reported and answered with
 * "Interner Fehler, Code …" (see [runReportedCommand]). The suspending executors above use it;
 * failures of synchronous executors are captured from Paper's "Command exception" log line.
 */
suspend fun <T> reportedCommand(sender: CommandSender, arguments: CommandArguments, block: suspend () -> T): T =
    runReportedCommand(
        player = (sender as? Player)?.let { ErrorPlayer(it.uniqueId, it.name) },
        command = runCatching { arguments.fullInput() }.getOrNull(),
        isExpected = { it is WrapperCommandSyntaxException || it is CommandSyntaxException },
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
    anyExecutor { sender, _ -> sender.sendMessage(help.render(sender.language(), sender::hasPermission)) }
}

/**
 * A click event that launches [onClick] when a player clicks it within [lifetime].
 */
fun playerClickEvent(
    lifetime: Duration = ClickCallback.DEFAULT_LIFETIME,
    onClick: suspend CoroutineScope.(Player) -> Unit
): ClickEvent<*> = ClickEvent.callback(
    ClickCallback.widen({ clicked ->
        plugin.launchIo { runServiceAction(clicked) { onClick(clicked) } }
    }, Player::class.java)
) { it.lifetime(lifetime) }

/** How long the confirmation buttons of destructive commands stay valid. */
val CONFIRMATION_LIFETIME: Duration = Duration.ofMinutes(1)

/**
 * The `[on|off]` argument, see [Toggle].
 */
class ToggleArgument(nodeName: String) : CustomArgument<Boolean, String>(StringArgument(nodeName), { info ->
    Toggle.parse(info.input())
        ?: throw CustomArgumentException.fromAdventureComponent(info.sender.translate(Toggle.INVALID_KEY))
}) {
    init {
        replaceSuggestions(ArgumentSuggestions.strings(Toggle.suggestions))
    }
}

fun CommandAPICommand.toggleArgument(nodeName: String, optional: Boolean = false): CommandAPICommand =
    withArguments(ToggleArgument(nodeName).setOptional(optional))

/** The node name of every page argument. */
const val PAGE_ARGUMENT = "page"

/** The optional `[page]` argument of every list. */
fun CommandAPICommand.pageArgument(): CommandAPICommand =
    withArguments(IntegerArgument(PAGE_ARGUMENT, 1).setOptional(true))

/** The page the sender asked for, the first one by default. */
val CommandArguments.page: Int get() = getOrDefaultUnchecked(PAGE_ARGUMENT, 1)
