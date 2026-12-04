package dev.slne.surf.core.microservice.connection

import dev.slne.surf.core.core.common.connection.rpc.ConnectionRpcService
import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.connection.config.SocialConfig
import dev.slne.surf.core.microservice.connection.repository.AccountsRepository
import dev.slne.surf.core.microservice.connection.rpc.ConnectionRpcServiceImpl
import dev.slne.surf.core.microservice.connection.table.AccountsTable
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.exists
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import java.nio.file.Path

/**
 * Social connections (Discord/Twitch account linking), formerly the standalone surf-player
 * microservice.
 */
object ConnectionMicroserviceModule : MicroserviceModule {
    private val log = logger()

    override fun loadConfig(dataPath: Path) {
        SocialConfig.load(dataPath)
    }

    /**
     * Creates nothing: [AccountsTable] is the website's Auth.js table in `public`, and the
     * microservice only knows three of its columns. If it is missing (no website on this
     * database), account links are reported as not linked instead of failing every call.
     */
    override suspend fun createTables() {
        val exists = AccountsTable.exists()
        AccountsRepository.tableAvailable = exists
        if (!exists) {
            log.atWarning().log(
                "Table %s (the website's account links) does not exist: Discord/Twitch links are " +
                        "disabled until it exists and the microservice restarts",
                AccountsTable.tableName
            )
        }
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<ConnectionRpcService>(ConnectionRpcServiceImpl)
    }
}
