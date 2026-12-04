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
     * Creates nothing: [AccountsTable] is the website's Auth.js table in `public`, owned by the
     * website (a partial copy would get in the way of the website's migrations), and the
     * microservice only knows three of its columns. If it is missing (wrong database, no website on
     * this database, or not migrated yet), account links are reported as not linked instead of
     * failing every call.
     */
    override suspend fun createTables() {
        val exists = AccountsTable.exists()
        AccountsRepository.tableAvailable = exists
        if (!exists) {
            log.atSevere().log(
                "Table %s (the website's account links) is missing (wrong database, or the website " +
                        "has not migrated it yet): Discord/Twitch links are disabled until it exists " +
                        "and the microservice restarts",
                AccountsTable.tableName
            )
        }
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<ConnectionRpcService>(ConnectionRpcServiceImpl)
    }
}
