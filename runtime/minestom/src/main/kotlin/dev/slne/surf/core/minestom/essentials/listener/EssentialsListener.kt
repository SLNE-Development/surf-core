package dev.slne.surf.core.minestom.essentials.listener

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.minestom.event.EventRegistrar
import dev.slne.surf.api.minestom.extension.addListener
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.essentials.command.RestartService
import dev.slne.surf.core.minestom.essentials.service.GodService
import dev.slne.surf.core.minestom.essentials.service.LastLocationService
import dev.slne.surf.core.minestom.essentials.service.SpectateService
import dev.slne.surf.core.minestom.essentials.util.variableGameMode
import net.minestom.server.entity.Player
import net.minestom.server.event.Event
import net.minestom.server.event.EventNode
import net.minestom.server.event.entity.EntityDamageEvent
import net.minestom.server.event.player.AsyncPlayerConfigurationEvent
import net.minestom.server.event.player.PlayerDeathEvent
import net.minestom.server.event.player.PlayerGameModeRequestEvent
import net.minestom.server.event.player.PlayerSpawnEvent

/** The state essentials keeps while players play: god mode, `/back`, the F3+F4 switcher, restarts. */
object EssentialsListener : EventRegistrar {
    override fun register(node: EventNode<Event>) {
        node.addListener<EntityDamageEvent> { event ->
            val player = event.entity as? Player ?: return@addListener
            if (GodService.isGod(player.uuid)) event.isCancelled = true
        }

        node.addListener<PlayerDeathEvent> { event -> LastLocationService.remember(event.player) }

        // The client sends the F3+F4 request only with permission level 2 or more.
        node.addListener<PlayerSpawnEvent> { event ->
            val player = event.player
            if (player.hasPermission(CorePermissions.Essentials.GAME_MODE_SWITCHER) && player.permissionLevel < 2) {
                player.permissionLevel = 2
            }
        }

        node.addListener<PlayerGameModeRequestEvent> { event ->
            val player = event.player
            val gameMode = event.requestedGameMode
            if (!player.hasPermission(CorePermissions.Essentials.GAME_MODE_SWITCHER) ||
                !player.hasPermission(CorePermissions.Essentials.gameMode(gameMode.name))
            ) {
                player.sendText {
                    appendErrorPrefix()
                    error("Du hast keine Berechtigung, in den Spielmodus ")
                    variableGameMode(gameMode)
                    error(" zu wechseln!")
                }
                return@addListener
            }

            player.gameMode = gameMode
            player.sendText {
                appendSuccessPrefix()
                success("Du hast den Spielmodus zu ")
                variableGameMode(gameMode)
                success(" gewechselt.")
            }
        }

        node.addListener<AsyncPlayerConfigurationEvent> { event ->
            if (RestartService.shuttingDown) {
                event.player.kick(buildText { error("Der Server wird neugestartet...") })
            }
        }
    }

    fun onQuit(player: Player) {
        GodService.forget(player.uuid)
        LastLocationService.forget(player.uuid)
        SpectateService.forget(player.uuid)
    }
}
