package dev.slne.surf.core.microservice.deathmessages

import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRpcService
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.deathmessages.table.DeathsTable
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi

/**
 * The deaths of the deathmessages feature. The Paper plugin used to open its own database
 * connection for them; it now reads and writes them through [DeathRpcService].
 */
object DeathMessagesMicroserviceModule : MicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(CoreSchemas.deathMessages, DeathsTable)
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<DeathRpcService>(DeathRepository)
    }
}
