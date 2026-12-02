package dev.slne.surf.core.minestom.command

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.coroutine.minestomBlockingScope
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.contentcreator.command.ContentCreatorAdminCommands
import dev.slne.surf.core.core.client.contentcreator.command.LiveStateDebugCommand
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.minimap.command.MapInfo
import dev.slne.surf.core.core.client.minimap.command.MinimapAdminCommands
import dev.slne.surf.core.core.client.minimap.command.sendMapInfo
import dev.slne.surf.core.core.client.minimap.command.sendReloadResult
import dev.slne.surf.core.core.client.minimap.config.CompanionConfigs
import dev.slne.surf.core.core.client.minimap.config.ReloadResult
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.minimap.MinimapMinestomFeature
import dev.slne.surf.core.minestom.minimap.platform.MinestomMinimapPlayer
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.launch
import net.minestom.server.entity.Player

/** The actions of `/surfcore contentcreator`. */
fun contentCreatorAdminActions() = listOf(
    MinestomAdminAction(
        "reload",
        CorePermissions.ContentCreator.ADMIN_RELOAD,
        ContentCreatorAdminCommands.RELOAD_DESCRIPTION
    ) {
        anyExecutorSuspend { sender, _ ->
            sender.sendMessage(ContentCreatorAdminCommands.reload(sender.language()))
        }
    },
    MinestomAdminAction(
        "debug",
        CorePermissions.ContentCreator.ADMIN_DEBUG,
        ContentCreatorAdminCommands.DEBUG_DESCRIPTION,
        ContentCreatorAdminCommands.DEBUG_ARGUMENTS
    ) {
        withSubcommand(subcommand("live") {
            playerExecutorSuspend { player, _ -> LiveStateDebugCommand.setTwitchState(player, player.uuid, PlatformState.ONLINE) }
        })
        withSubcommand(subcommand("offline") {
            playerExecutorSuspend { player, _ -> LiveStateDebugCommand.setTwitchState(player, player.uuid, PlatformState.OFFLINE) }
        })
    },
)

/** The actions of `/surfcore minimap`. */
fun minimapAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Minimap.ADMIN_RELOAD, MinimapAdminCommands.RELOAD_DESCRIPTION) {
        anyExecutor { sender, _ ->
            // Loading from the config store would stall the tick thread the command runs on.
            minestomBlockingScope.launch {
                val result = CompanionConfigs.reload()

                if (result is ReloadResult.Reloaded) {
                    MinimapMinestomFeature.syncOnlinePlayers()
                }

                sender.sendReloadResult(result)
            }
        }
    },
    MinestomAdminAction(
        "info",
        CorePermissions.Minimap.ADMIN_INFO,
        MinimapAdminCommands.INFO_DESCRIPTION,
        MinimapAdminCommands.INFO_ARGUMENTS
    ) {
        visibleLocalPlayerArgument(MinimapAdminCommands.PLAYER_ARGUMENT)
        anyExecutor { sender, args ->
            val target: Player = args.get(MinimapAdminCommands.PLAYER_ARGUMENT)
            target.scheduler().scheduleNextTick {
                val instance = target.instance ?: return@scheduleNextTick
                sender.sendMapInfo(MapInfo.of(MinestomMinimapPlayer(target, instance), target.username, CompanionConfigs.current))
            }
        }
    },
)
