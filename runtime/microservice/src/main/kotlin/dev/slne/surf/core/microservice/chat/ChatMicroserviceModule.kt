package dev.slne.surf.core.microservice.chat

import dev.slne.surf.core.core.common.chat.rpc.ChatFunctionalityRpcService
import dev.slne.surf.core.core.common.chat.rpc.ChatHistoryRpcService
import dev.slne.surf.core.core.common.chat.rpc.ChatIgnoreRpcService
import dev.slne.surf.core.core.common.chat.rpc.ChatModerationRpcService
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.chat.rpc.ChatFunctionalityRpcServiceImpl
import dev.slne.surf.core.microservice.chat.rpc.ChatHistoryRpcServiceImpl
import dev.slne.surf.core.microservice.chat.rpc.ChatIgnoreRpcServiceImpl
import dev.slne.surf.core.microservice.chat.rpc.ChatModerationRpcServiceImpl
import dev.slne.surf.core.microservice.chat.table.FunctionalityTable
import dev.slne.surf.core.microservice.chat.table.HistoryTable
import dev.slne.surf.core.microservice.chat.table.IgnoreListTable
import dev.slne.surf.core.microservice.chat.table.ModerationsTable
import dev.slne.surf.core.microservice.chat.table.dropLegacyIgnoreListForeignKeys
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi

object ChatMicroserviceModule : MicroserviceModule {
    override suspend fun createTables() {
        createSchemaWithTables(
            CoreSchemas.chat,
            FunctionalityTable,
            HistoryTable,
            IgnoreListTable,
            ModerationsTable
        )
        dropLegacyIgnoreListForeignKeys()
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<ChatHistoryRpcService>(ChatHistoryRpcServiceImpl)
        rabbit.registerReportedRpcService<ChatFunctionalityRpcService>(ChatFunctionalityRpcServiceImpl)
        rabbit.registerReportedRpcService<ChatIgnoreRpcService>(ChatIgnoreRpcServiceImpl)
        rabbit.registerReportedRpcService<ChatModerationRpcService>(ChatModerationRpcServiceImpl)
    }
}
