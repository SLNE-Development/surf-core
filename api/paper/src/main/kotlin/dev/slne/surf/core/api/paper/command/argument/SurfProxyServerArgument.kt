package dev.slne.surf.core.api.paper.command.argument

import dev.slne.surf.core.api.command.CommandArgumentLookups
import dev.jorel.commandapi.CommandAPICommand
import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.StringArgument
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.server.SurfProxyServer

public class SurfProxyServerArgument(nodeName: String) :
    CustomArgument<SurfProxyServer, String>(StringArgument(nodeName), { info ->
        SurfCoreApi.proxy(info.input)
            ?: throw CustomArgumentException.fromAdventureComponent(
                SurfCoreApi.translate(info.sender, "common.command.proxy-server-not-found")
            )
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection {
                CommandArgumentLookups.proxyServerNames()
            }
        )
    }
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