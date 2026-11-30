package dev.slne.surf.core.microservice.playtime

import dev.slne.surf.core.core.common.playtime.rpc.PlaytimeRpcService
import dev.slne.surf.core.microservice.PlayerMicroserviceModule
import dev.slne.surf.core.microservice.PlayerSchemas
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeSessionsTable
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeStreakPausesTable
import dev.slne.surf.core.microservice.playtime.db.table.PlaytimeStreaksTable
import dev.slne.surf.core.microservice.playtime.rpc.PlaytimeRpcServiceImpl
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi

object PlaytimeMicroserviceModule : PlayerMicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(
            PlayerSchemas.playtime,
            PlaytimeSessionsTable,
            PlaytimeStreaksTable,
            PlaytimeStreakPausesTable
        )
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<PlaytimeRpcService>(PlaytimeRpcServiceImpl)
    }
}
