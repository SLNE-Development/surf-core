package dev.slne.surf.core.minestom.command

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.api.minestom.coroutine.minestomBlockingScope
import dev.slne.surf.core.api.contentcreator.platform.PlatformState
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.contentcreator.command.LiveStateDebugCommand
import dev.slne.surf.core.core.client.contentcreator.config.reloadContentCreatorConfig
import dev.slne.surf.core.core.client.minimap.command.MapInfo
import dev.slne.surf.core.core.client.minimap.command.sendMapInfo
import dev.slne.surf.core.core.client.minimap.command.sendReloadResult
import dev.slne.surf.core.core.client.minimap.config.CompanionConfigs
import dev.slne.surf.core.core.client.minimap.config.ReloadResult
import dev.slne.surf.core.core.client.nametag.command.NametagCommands
import dev.slne.surf.core.core.client.tab.command.reloadTablist
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.minimap.MinimapMinestomFeature
import dev.slne.surf.core.minestom.minimap.platform.MinestomMinimapPlayer
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.launch
import net.minestom.server.entity.Player

/** The actions of `/surfcore tab`. */
fun tabAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Tab.ADMIN_RELOAD, "Lädt die Tablist-Konfiguration neu") {
        anyExecutor { sender, _ ->
            val millis = measureTimeMillis { reloadTablist() }
            sender.sendMessage(CommandMessages.configReloaded("tab", millis))
        }
    },
)

/** The actions of `/surfcore nametag`. */
fun nametagAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Nametag.ADMIN_RELOAD, "Lädt die Nametag-Konfiguration neu") {
        anyExecutorSuspend { sender, _ -> sender.sendMessage(NametagCommands.reload()) }
    },
)

/** The actions of `/surfcore contentcreator`. */
fun contentCreatorAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.ContentCreator.ADMIN_RELOAD, "Lädt die Content-Creator-Konfiguration neu") {
        anyExecutorSuspend { sender, _ ->
            val millis = measureTimeMillis { reloadContentCreatorConfig() }
            sender.sendMessage(CommandMessages.configReloaded("contentcreator", millis))
        }
    },
    MinestomAdminAction(
        "debug",
        CorePermissions.ContentCreator.ADMIN_DEBUG,
        "Setzt deinen eigenen Twitch-Live-Status zum Testen",
        "<live|offline>"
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
    MinestomAdminAction("reload", CorePermissions.Minimap.ADMIN_RELOAD, "Lädt die Minimap-Konfiguration neu") {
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
        "Zeigt, was ein Spieler auf diesem Server von den Karten-Mods bekommt",
        "<spieler>"
    ) {
        visibleLocalPlayerArgument("spieler")
        anyExecutor { sender, args ->
            val target: Player = args.get("spieler")
            target.scheduler().scheduleNextTick {
                val instance = target.instance ?: return@scheduleNextTick
                sender.sendMapInfo(MapInfo.of(MinestomMinimapPlayer(target, instance), target.username, CompanionConfigs.current))
            }
        }
    },
)
