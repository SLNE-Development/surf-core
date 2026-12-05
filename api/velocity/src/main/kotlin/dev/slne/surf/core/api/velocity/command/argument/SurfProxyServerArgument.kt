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
import dev.slne.surf.core.api.server.SurfProxyServer

public open class SurfProxyServerArgument(nodeName: String) :
    Argument<SurfProxyServer>(nodeName, StringArgumentType::string) {
    override fun getPrimitiveType(): Class<SurfProxyServer> {
        return SurfProxyServer::class.java
    }

    init {
        // Suggested like on Paper and Minestom (the proxy had no suggestions for this argument).
        replaceSuggestions(ArgumentSuggestions.stringCollection { CommandArgumentLookups.proxyServerNames() })
    }

    override fun getArgumentType(): CommandAPIArgumentType? {
        return CommandAPIArgumentType.PRIMITIVE_STRING
    }

    override fun <Source> parseArgument(
        cmdCtx: CommandContext<Source>,
        key: String,
        previousArgs: CommandArguments,
    ): SurfProxyServer = SurfCoreApi.proxy(StringArgumentType.getString(cmdCtx, key))
        .takeIf { it?.isProxy() == true }
        ?: throw SimpleCommandExceptionType(
            VelocityBrigadierMessage.tooltip(
                SurfCoreApi.translate(cmdCtx.source as? Audience ?: Audience.empty(), "common.command.proxy-server-not-found")
            )
        ).create()
}

public inline fun CommandTree.surfProxyServerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    SurfProxyServerArgument(nodeName).setOptional(optional).apply(block)
)

public inline fun Argument<*>.surfProxyServerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    SurfProxyServerArgument(nodeName).setOptional(optional).apply(block)
)

public inline fun CommandAPICommand.surfProxyServerArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandAPICommand =
    withArguments(SurfProxyServerArgument(nodeName).setOptional(optional).apply(block))