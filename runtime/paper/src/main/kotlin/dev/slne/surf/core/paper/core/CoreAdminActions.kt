package dev.slne.surf.core.paper.core

import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.playerExecutor
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.core.api.paper.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.paper.command.argument.surfProxyServerArgument
import dev.slne.surf.core.api.paper.util.surfPlayer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.admin.SurfCoreCommandHandler
import dev.slne.surf.core.core.common.network.NetworkSendCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.plugin

/**
 * surf-core's former `/surfcore reload|clearinternalplayercache|testawaitingsend`, now
 * `/surfcore core …`. They keep surf-core's permission `surf.core.command.core` until the
 * permission registry moves them to `surf.core.admin.core.<action>`.
 */
fun coreAdminActions(): List<PaperAdminAction> = listOf(
    PaperAdminAction(
        name = "reload",
        permission = CorePermissions.Core.COMMAND_CORE,
        description = "Lädt die Server-Konfiguration (config.yml) neu",
    ) {
        anyExecutor { executor, _ ->
            PaperCoreBootstrap.surfServerConfiguration.reload()
            SurfCoreCommandHandler.configReloaded(executor)
        }
    },
    PaperAdminAction(
        name = "clearinternalplayercache",
        permission = CorePermissions.Core.COMMAND_CORE,
        description = "Leert die Spieler-Caches und synchronisiert alle Server neu",
    ) {
        anyExecutor { executor, _ ->
            SurfCoreCommandHandler.clearInternalPlayerCache(executor)
        }
    },
    PaperAdminAction(
        name = "testawaitingsend",
        permission = CorePermissions.Core.COMMAND_CORE,
        description = "Testet das Senden mit Rückmeldung auf einen Server oder Proxy",
        arguments = "server|proxy <ziel>",
    ) {
        subcommand("server") {
            surfBackendServerArgument("backend")
            playerExecutor { player, args ->
                val surfPlayer = player.surfPlayer
                val backend: SurfServer by args

                plugin.launch {
                    NetworkSendCommandHandler.sendSelf(player, surfPlayer, backend)
                }
            }
        }

        subcommand("proxy") {
            surfProxyServerArgument("proxy")
            playerExecutor { player, args ->
                val surfPlayer = player.surfPlayer
                val proxy: SurfProxyServer by args

                plugin.launch {
                    NetworkSendCommandHandler.sendSelf(player, surfPlayer, proxy)
                }
            }
        }
    },
)
