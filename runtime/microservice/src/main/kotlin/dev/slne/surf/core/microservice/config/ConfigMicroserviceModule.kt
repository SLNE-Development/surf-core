package dev.slne.surf.core.microservice.config

import dev.slne.surf.core.core.common.config.rpc.ConfigRpcService
import dev.slne.surf.core.microservice.PlayerMicroserviceModule
import dev.slne.surf.core.microservice.PlayerSchemas
import dev.slne.surf.core.microservice.config.rpc.ConfigRpcServiceImpl
import dev.slne.surf.core.microservice.config.table.ConfigEntriesTable
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi

/** The config store (plan §9): table `config_entries` in surf-core's schema and its RPC service. */
object ConfigMicroserviceModule : PlayerMicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(PlayerSchemas.core, ConfigEntriesTable)
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<ConfigRpcService>(ConfigRpcServiceImpl)
    }
}
