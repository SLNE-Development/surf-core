package dev.slne.surf.core.velocity.command

import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.command.VelocityBrigadierMessage
import com.velocitypowered.api.proxy.Player
import dev.jorel.commandapi.CommandAPI
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.VelocityExecutable
import dev.jorel.commandapi.executors.CommandArguments
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.velocity.command.executors.anyExecutorSuspend as surfAnyExecutorSuspend
import dev.slne.surf.api.velocity.command.executors.playerExecutorSuspend as surfPlayerExecutorSuspend
import dev.slne.surf.core.core.client.command.AdminActionHelp
import dev.slne.surf.core.core.client.command.AdminCommandHelp
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.INTERACTIVE_RPC_TIMEOUT
import dev.slne.surf.core.core.client.command.errorMessage
import dev.slne.surf.core.core.client.command.runReportedCommand
import dev.slne.surf.core.core.client.command.runServiceCall
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.command.serviceUnavailableMessage
import dev.slne.surf.core.i18n.Languages
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.monitoring.error.ErrorPlayer
import com.mojang.brigadier.exceptions.CommandSyntaxException
import dev.jorel.commandapi.exceptions.WrapperCommandSyntaxException
import dev.slne.surf.core.velocity.VelocityFeature
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import net.kyori.adventure.text.Component

/**
 * Aborts the running command and shows [message] to its sender as an error.
 */
fun failCommand(message: String): Nothing = failCommand(errorMessage(message))

/**
 * Aborts the running command and shows [message], which carries its own prefix, to its sender.
 */
fun failCommand(message: Component): Nothing =
    throw CommandAPI.failWithMessage(VelocityBrigadierMessage.tooltip(message))

/**
 * Runs [block], which calls the microservice, waiting at most [timeout] (no limit when `null`); if
 * the microservice cannot be reached the command fails with [CommandMessages.SERVICE_UNAVAILABLE_KEY]
 * in the sender's [language].
 */
suspend fun <T> serviceCall(
    timeout: Duration? = INTERACTIVE_RPC_TIMEOUT,
    language: () -> String = { Languages.FALLBACK },
    block: suspend CoroutineScope.() -> T,
): T = runServiceCall(timeout, { failCommand(serviceUnavailableMessage(language())) }, block)

/**
 * surf-api's `anyExecutorSuspend` with the executor run as a [serviceCall]: every suspending
 * command of surf-core reports an unreachable microservice the same way, after [timeout].
 */
fun VelocityExecutable<*>.anyExecutorSuspend(
    timeout: Duration? = INTERACTIVE_RPC_TIMEOUT,
    executor: suspend CoroutineScope.(CommandSource, CommandArguments) -> Unit,
) = surfAnyExecutorSuspend { sender, arguments ->
    reportedCommand(sender, arguments) { serviceCall(timeout, sender::language) { executor(sender, arguments) } }
}

/**
 * surf-api's `playerExecutorSuspend` with the executor run as a [serviceCall], see
 * [anyExecutorSuspend].
 */
fun VelocityExecutable<*>.playerExecutorSuspend(
    timeout: Duration? = INTERACTIVE_RPC_TIMEOUT,
    executor: suspend CoroutineScope.(Player, CommandArguments) -> Unit,
) = surfPlayerExecutorSuspend { player, arguments ->
    reportedCommand(player, arguments) { serviceCall(timeout, player::language) { executor(player, arguments) } }
}

/**
 * Runs a command executor; an unexpected exception is reported and answered with
 * "Interner Fehler, Code …" (see [runReportedCommand]).
 */
suspend fun <T> reportedCommand(sender: CommandSource, arguments: CommandArguments, block: suspend () -> T): T =
    runReportedCommand(
        player = (sender as? Player)?.let { ErrorPlayer(it.uniqueId, it.username) },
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
fun CommandSource.reply(outcome: CommandOutcome) {
    when (outcome) {
        is CommandOutcome.Reply -> sendMessage(outcome.message)
        is CommandOutcome.Failure -> failCommand(outcome.message)
        CommandOutcome.Silent -> Unit
    }
}

/**
 * One action of a feature below `/surfcorevelocity <feature>`.
 *
 * [configure] adds the arguments and executors to the action's subcommand; the subcommand already
 * requires [permission].
 */
class VelocityAdminAction(
    val name: String,
    val permission: String,
    val description: String,
    val arguments: String = "",
    val configure: CommandAPICommand.() -> Unit,
) {
    val help get() = AdminActionHelp(name, arguments, description, permission)
}

/**
 * The single admin command of the Velocity plugin, `/surfcorevelocity`. It never shares its name
 * with a backend command, since a backend command of the same name would take precedence in game.
 */
object VelocityAdminCommand {
    const val NAME = "surfcorevelocity"

    fun register(features: List<VelocityFeature>) {
        val subtrees = features.flatMap { it.adminSubtrees().entries }
            .associate { it.key to it.value }
            .filterValues { it.isNotEmpty() }
        val help = subtrees.mapValues { (_, actions) -> actions.map { it.help } }

        commandAPICommand(NAME) {
            withPermission(CorePermissions.Admin.ROOT)

            anyExecutor { sender, _ ->
                sender.sendMessage(AdminCommandHelp.overview(NAME, help, sender.language(), sender::hasPermission))
            }

            for ((feature, actions) in subtrees) {
                subcommand(feature) {
                    withRequirement { sender -> actions.any { sender.hasPermission(it.permission) } }

                    anyExecutor { sender, _ ->
                        sender.sendMessage(
                            AdminCommandHelp.feature(
                                NAME, feature, help.getValue(feature), sender.language(), sender::hasPermission
                            )
                        )
                    }

                    for (action in actions) {
                        subcommand(action.name) {
                            withPermission(action.permission)
                            action.configure(this)
                        }
                    }
                }
            }
        }
    }
}
