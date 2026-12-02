package dev.slne.surf.core.microservice.player

import dev.slne.surf.core.core.common.player.rpc.HistoryRpcService
import dev.slne.surf.core.core.common.player.rpc.PlayerRpcService
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.core.microservice.player.rpc.HistoryRpcServiceImpl
import dev.slne.surf.core.microservice.player.rpc.PlayerRpcServiceImpl
import dev.slne.surf.core.microservice.player.table.SurfPlayerIpAddressHistoriesTable
import dev.slne.surf.core.microservice.player.table.SurfPlayerNameHistoriesTable
import dev.slne.surf.core.microservice.player.table.SurfPlayerTexturesHistoriesTable
import dev.slne.surf.core.microservice.player.table.SurfPlayersTable
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi

/**
 * The player registry and the name/IP/skin histories (features `player` and `history`), formerly
 * surf-core's own microservice. Its tables stay where they were: schema [CoreSchemas.core]
 * (`surf-core`).
 */
object PlayerMicroserviceModule : MicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(
            CoreSchemas.core,
            SurfPlayersTable,
            SurfPlayerNameHistoriesTable,
            SurfPlayerIpAddressHistoriesTable,
            SurfPlayerTexturesHistoriesTable,
        )
        // "surf-core".surf_player_errros of the former error codes is no longer written (codes
        // are Sentry event ids now, docs/error-reporting.md); the table stays until it is
        // dropped by hand after the cutover (docs/deployment-checklist.md).
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<PlayerRpcService>(PlayerRpcServiceImpl)
        rabbit.registerReportedRpcService<HistoryRpcService>(HistoryRpcServiceImpl)
    }
}
