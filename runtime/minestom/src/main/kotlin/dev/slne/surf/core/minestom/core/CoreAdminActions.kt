package dev.slne.surf.core.minestom.core

import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.playerExecutorSuspend
import dev.slne.surf.api.minestom.command.dsl.subcommand
import dev.slne.surf.core.api.minestom.command.argument.surfBackendServerArgument
import dev.slne.surf.core.api.minestom.command.argument.surfProxyServerArgument
import dev.slne.surf.core.api.minestom.util.surfPlayer
import dev.slne.surf.core.api.server.SurfProxyServer
import dev.slne.surf.core.api.server.SurfServer
import dev.slne.surf.core.core.common.admin.SurfCoreCommandHandler
import dev.slne.surf.core.core.common.network.NetworkSendCommandHandler
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.MinestomAdminAction

/**
 * surf-core's former `/surfcore reload|clearinternalplayercache|testawaitingsend`, now
 * `/surfcore core …`. They keep surf-core's permission `surf.core.command.core` until the
 * permission registry moves them to `surf.core.admin.core.<action>`.
 */
fun coreAdminActions(): List<MinestomAdminAction> = listOf(
    MinestomAdminAction(
        name = "reload",
        permission = CorePermissions.Core.COMMAND_CORE,
        description = "Lädt die Server-Konfiguration (config.yml) neu",
    ) {
        anyExecutor { executor, _ ->
            CoreMinestomFeature.surfServerConfiguration.reload()
            SurfCoreCommandHandler.configReloaded(executor)
        }
    },
    MinestomAdminAction(
        name = "clearinternalplayercache",
        permission = CorePermissions.Core.COMMAND_CORE,
        description = "Leert die Spieler-Caches und synchronisiert alle Server neu",
    ) {
        anyExecutor { executor, _ ->
            SurfCoreCommandHandler.clearInternalPlayerCache(executor)
        }
    },
    MinestomAdminAction(
        name = "testawaitingsend",
        permission = CorePermissions.Core.COMMAND_CORE,
        description = "Testet das Senden mit Rückmeldung auf einen Server oder Proxy",
        arguments = "server|proxy <ziel>",
    ) {
        subcommand("server") {
            surfBackendServerArgument("backend")
            playerExecutorSuspend { player, args ->
                val surfPlayer = player.surfPlayer
                val backend: SurfServer by args

                NetworkSendCommandHandler.sendSelf(player, surfPlayer, backend)
            }
        }

        subcommand("proxy") {
            surfProxyServerArgument("proxy")
            playerExecutorSuspend { player, args ->
                val surfPlayer = player.surfPlayer
                val proxy: SurfProxyServer by args

                NetworkSendCommandHandler.sendSelf(player, surfPlayer, proxy)
            }
        }
    },
)
