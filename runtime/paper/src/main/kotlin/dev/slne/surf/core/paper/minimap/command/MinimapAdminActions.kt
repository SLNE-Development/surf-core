package dev.slne.surf.core.paper.minimap.command

import com.github.shynixn.mccoroutine.folia.asyncDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.minimap.command.MapInfo
import dev.slne.surf.core.core.client.minimap.command.MinimapAdminCommands
import dev.slne.surf.core.core.client.minimap.command.sendMapInfo
import dev.slne.surf.core.core.client.minimap.command.sendReloadResult
import dev.slne.surf.core.core.client.minimap.config.CompanionConfigs
import dev.slne.surf.core.core.client.minimap.config.ReloadResult
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.visibleLocalPlayerArgument
import dev.slne.surf.core.paper.minimap.PaperMinimapFeature
import dev.slne.surf.core.paper.minimap.platform.PaperMinimapPlayer
import dev.slne.surf.core.paper.minimap.tracker.PaperTracker
import dev.slne.surf.core.paper.plugin
import org.bukkit.entity.Player

/**
 * The actions of `/surfcore minimap`.
 */
fun minimapAdminActions() = listOf(
    PaperAdminAction("reload", CorePermissions.Minimap.ADMIN_RELOAD, MinimapAdminCommands.RELOAD_DESCRIPTION) {
        anyExecutor { sender, _ ->
            // Loading from the config store would stall the main or region thread the command runs on.
            plugin.launch(plugin.asyncDispatcher) {
                val result = CompanionConfigs.reload()

                if (result is ReloadResult.Reloaded) {
                    PaperMinimapFeature.applySettings()
                }

                sender.sendReloadResult(result)
            }
        }
    },

    PaperAdminAction(
        "info",
        CorePermissions.Minimap.ADMIN_INFO,
        MinimapAdminCommands.INFO_DESCRIPTION,
        MinimapAdminCommands.INFO_ARGUMENTS
    ) {
        visibleLocalPlayerArgument(MinimapAdminCommands.PLAYER_ARGUMENT)
        anyExecutor { sender, args ->
            val target = args.get(MinimapAdminCommands.PLAYER_ARGUMENT) as Player
            // The player's channels, world and tracker state are read on their own thread.
            target.scheduler.run(plugin, {
                val info = MapInfo.of(
                    PaperMinimapPlayer(target),
                    target.name,
                    CompanionConfigs.current,
                    PaperTracker.info(target),
                )
                sender.sendMapInfo(info)
            }, null)
        }
    },
)
