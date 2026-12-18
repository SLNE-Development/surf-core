package dev.slne.surf.core.api.minestom.command.argument

import dev.slne.surf.core.api.command.CommandArgumentLookups
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.minestom.command.CommandAPI
import dev.slne.surf.api.minestom.command.CommandAPICommand
import dev.slne.surf.api.minestom.command.CommandTree
import dev.slne.surf.api.minestom.command.argument.Argument
import dev.slne.surf.api.minestom.command.argument.CustomArgument
import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.api.SurfCoreApi
import dev.slne.surf.core.api.server.SurfServer

public class SurfBackendServerArgument(nodeName: String) :
    CustomArgument<SurfServer, String>(StringArgument(nodeName), { info ->
        SurfCoreApi
            .getServerByName(info.currentInput)
            .takeIf { it?.isBackend() == true }
            ?: CommandAPI.failWithMessage(SurfCoreApi.translate(info.sender, "common.command.backend-server-not-found"))
    }) {

    init {
        replaceSuggestions(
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