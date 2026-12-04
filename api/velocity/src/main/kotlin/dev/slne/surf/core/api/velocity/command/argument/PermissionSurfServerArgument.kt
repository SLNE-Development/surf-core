package dev.slne.surf.core.api.velocity.command.argument

import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import com.velocitypowered.api.command.CommandSource
import com.velocitypowered.api.command.VelocityBrigadierMessage
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CommandAPIArgumentType
import dev.jorel.commandapi.executors.CommandArguments
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.command.CommandArgumentLookups
import dev.slne.surf.core.api.server.CommonSurfServer
import net.kyori.adventure.audience.Audience

/**
 * A server of the network (backend or proxy) the sender may pick: they need its permission
 * `surf.core.server.<name>` or `surf.core.server.*`. Suggests only those servers; any other name
 * fails like an unknown server. Same as on Paper and Minestom.
 */
public open class PermissionSurfServerArgument(nodeName: String) :
    Argument<CommonSurfServer>(nodeName, StringArgumentType::string) {
    override fun getPrimitiveType(): Class<CommonSurfServer> = CommonSurfServer::class.java

    override fun getArgumentType(): CommandAPIArgumentType? = CommandAPIArgumentType.PRIMITIVE_STRING

    override fun <Source> parseArgument(
        cmdCtx: CommandContext<Source>,
        key: String,
        previousArgs: CommandArguments,
    ): CommonSurfServer {
        val source = cmdCtx.source as? CommandSource
        return CommandArgumentLookups.permittedServer(
            StringArgumentType.getString(cmdCtx, key),
            hasPermission = { source?.hasPermission(it) == true },
        ) ?: throw SimpleCommandExceptionType(
            VelocityBrigadierMessage.tooltip(
                SurfCoreApi.translate(source as? Audience ?: Audience.empty(), "common.command.server-not-found")
            )
        ).create()
    }

    init {
        replaceSuggestions(
            ArgumentSuggestions.stringCollection { info ->
                CommandArgumentLookups.permittedServerNames(info.sender::hasPermission)
            }
        )
    }
}

public inline fun CommandTree.permissionSurfServerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    PermissionSurfServerArgument(nodeName).setOptional(optional).apply(block)
)

public inline fun Argument<*>.permissionSurfServerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    PermissionSurfServerArgument(nodeName).setOptional(optional).apply(block)
)

public inline fun CommandAPICommand.permissionSurfServerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandAPICommand =
    withArguments(PermissionSurfServerArgument(nodeName).setOptional(optional).apply(block))
