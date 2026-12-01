package dev.slne.surf.core.minestom.essentials.listener

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.minestom.event.EventRegistrar
import dev.slne.surf.api.minestom.extension.addListener
import dev.slne.surf.api.minestom.permission.hasPermission
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.essentials.command.RestartService
import dev.slne.surf.core.minestom.essentials.service.GodService
import dev.slne.surf.core.minestom.essentials.service.LastLocationService
import dev.slne.surf.core.minestom.essentials.service.SpectateService
import net.kyori.adventure.text.Component
import net.minestom.server.entity.GameMode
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
                player.sendTranslated("essentials.listener.gamemode-switch-denied", "gamemode" to gameModeComponent(gameMode))
                return@addListener
            }

            player.gameMode = gameMode
            player.sendTranslated("essentials.listener.gamemode-switched", "gamemode" to gameModeComponent(gameMode))
        }

        node.addListener<AsyncPlayerConfigurationEvent> { event ->
            if (RestartService.shuttingDown) {
                event.player.kick(event.player.translate("essentials.restart.kick"))
            }
        }
    }

    /** The client-translated name of [gameMode] in the variable colour. */
    private fun gameModeComponent(gameMode: GameMode): Component =
        Component.translatable("gameMode.${gameMode.name.lowercase()}", Colors.VARIABLE_VALUE)

    fun onQuit(player: Player) {
        GodService.forget(player.uuid)
        LastLocationService.forget(player.uuid)
        SpectateService.forget(player.uuid)
    }
}
