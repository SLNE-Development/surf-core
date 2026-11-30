package dev.slne.surf.core.microservice.settings

import dev.slne.surf.core.core.common.settings.rpc.SettingsRpcService
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.core.microservice.settings.rpc.SettingsRpcServiceImpl
import dev.slne.surf.core.microservice.settings.table.SettingEntriesTable
import dev.slne.surf.core.microservice.settings.table.SettingsTable
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi

object SettingsMicroserviceModule : MicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(CoreSchemas.settings, SettingsTable, SettingEntriesTable)
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<SettingsRpcService>(SettingsRpcServiceImpl)
    }
}
