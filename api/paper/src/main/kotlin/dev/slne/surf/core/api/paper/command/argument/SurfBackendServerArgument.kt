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
import dev.slne.surf.core.api.server.SurfServer

public class SurfBackendServerArgument(nodeName: String) :
    CustomArgument<SurfServer, String>(StringArgument(nodeName), { info ->
        SurfCoreApi.server(info.input).takeIf { it?.isBackend() == true }
            ?: throw CustomArgumentException.fromAdventureComponent(
                SurfCoreApi.translate(info.sender, "common.command.backend-server-not-found")
            )
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection {
                CommandArgumentLookups.backendServerNames()
            }
        )
    }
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