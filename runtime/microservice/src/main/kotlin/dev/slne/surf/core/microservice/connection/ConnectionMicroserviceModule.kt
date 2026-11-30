package dev.slne.surf.core.microservice.connection

import dev.slne.surf.core.core.common.connection.rpc.ConnectionRpcService
import dev.slne.surf.core.microservice.PlayerMicroserviceModule
import dev.slne.surf.core.microservice.connection.config.SocialConfig
import dev.slne.surf.core.microservice.connection.rpc.ConnectionRpcServiceImpl
import dev.slne.surf.core.microservice.connection.table.AccountsTable
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.SchemaUtils
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import java.nio.file.Path

/**
 * Social connections (Discord/Twitch account linking), formerly the standalone surf-player
 * microservice.
 */
object ConnectionMicroserviceModule : PlayerMicroserviceModule {
    override fun loadConfig(dataPath: Path) {
        SocialConfig.load(dataPath)
    }

    /** [AccountsTable] lives in the `public` schema owned by the website, so no schema is created. */
    override suspend fun createTables() {
        SchemaUtils.create(AccountsTable)
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<ConnectionRpcService>(ConnectionRpcServiceImpl)
    }
}
