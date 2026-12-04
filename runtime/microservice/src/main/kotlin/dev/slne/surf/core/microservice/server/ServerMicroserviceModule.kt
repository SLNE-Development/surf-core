package dev.slne.surf.core.microservice.server

import dev.slne.surf.core.core.common.server.rpc.ServerCatalogRpcService
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.core.microservice.server.rpc.ServerCatalogRpcServiceImpl
import dev.slne.surf.core.microservice.server.table.ServerCatalogTable
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi

/**
 * The persistent server catalog (feature `server`, API-03): the identity of every server and
 * proxy that ever registered, queryable while it is not running. Schema [CoreSchemas.core].
 */
object ServerMicroserviceModule : MicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(CoreSchemas.core, ServerCatalogTable)
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<ServerCatalogRpcService>(ServerCatalogRpcServiceImpl)
    }
}
