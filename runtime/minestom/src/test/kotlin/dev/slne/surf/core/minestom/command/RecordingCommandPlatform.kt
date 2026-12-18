@file:OptIn(InternalSurfApi::class)

package dev.slne.surf.core.minestom.command

import dev.slne.surf.api.minestom.command.CommandDefinition
import dev.slne.surf.api.minestom.command.RegisteredCommand
import dev.slne.surf.api.minestom.command.internal.CommandAPIPlatform
import dev.slne.surf.api.shared.api.util.InternalSurfApi
import net.minestom.server.command.CommandSender

/**
 * Records what commands register instead of handing it to a server, so a test runs them through
 * surf-api's validation (argument order, node names, executable paths), which otherwise only runs
 * when the server registers them. Install with `CommandAPI.installPlatform`.
 */
class RecordingCommandPlatform : CommandAPIPlatform {
    val registered = mutableListOf<CommandDefinition>()

    override fun register(definition: CommandDefinition, namespace: String?): RegisteredCommand {
        registered += definition
        return RegisteredCommand(definition.name, definition.aliases, namespace)
    }

    override fun unregister(name: String) = false
    override fun execute(sender: CommandSender, input: String) = 0
}
