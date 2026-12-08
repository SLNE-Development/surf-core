package dev.slne.surf.core.api.velocity.command.argument

import dev.slne.surf.core.api.command.CommandArgumentLookups
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import com.velocitypowered.api.command.VelocityBrigadierMessage
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CommandAPIArgumentType
import dev.jorel.commandapi.executors.CommandArguments
import net.kyori.adventure.audience.Audience
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.server.CommonSurfServer

/**
 * A backend server of the network. Typed as [CommonSurfServer] for compatibility, while Paper and
 * Minestom return `SurfServer`: the value is always a backend, so `as SurfServer` is safe.
 */
public open class SurfBackendServerArgument(nodeName: String) :
    Argument<CommonSurfServer>(nodeName, StringArgumentType::string) {
    override fun getPrimitiveType(): Class<CommonSurfServer> {
        return CommonSurfServer::class.java
    }

    init {
        // Suggested like on Paper and Minestom (the proxy had no suggestions for this argument).
        replaceSuggestions(ArgumentSuggestions.stringCollection { CommandArgumentLookups.backendServerNames() })
    }

    override fun getArgumentType(): CommandAPIArgumentType? {
        return CommandAPIArgumentType.PRIMITIVE_STRING
    }

    override fun <Source> parseArgument(
        cmdCtx: CommandContext<Source>,
        key: String,
        previousArgs: CommandArguments,
    ): CommonSurfServer = SurfCoreApi.server(StringArgumentType.getString(cmdCtx, key))
        .takeIf { it?.isBackend() == true }
        ?: throw SimpleCommandExceptionType(
            VelocityBrigadierMessage.tooltip(
                SurfCoreApi.translate(cmdCtx.source as? Audience ?: Audience.empty(), "common.command.backend-server-not-found")
            )
        ).create()
}

public inline fun CommandTree.surfBackendServerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    SurfBackendServerArgument(nodeName).setOptional(optional).apply(block)
)

public inline fun Argument<*>.surfBackendServerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    SurfBackendServerArgument(nodeName).setOptional(optional).apply(block)
)

public inline fun CommandAPICommand.surfBackendServerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandAPICommand =
    withArguments(SurfBackendServerArgument(nodeName).setOptional(optional).apply(block))