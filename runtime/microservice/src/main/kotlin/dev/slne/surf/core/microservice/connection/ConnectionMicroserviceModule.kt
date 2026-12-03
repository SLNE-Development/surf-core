package dev.slne.surf.core.microservice.connection

import dev.slne.surf.core.core.common.connection.rpc.ConnectionRpcService
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.connection.config.SocialConfig
import dev.slne.surf.core.microservice.connection.rpc.ConnectionRpcServiceImpl
import dev.slne.surf.core.microservice.connection.table.AccountsTable
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.api.core.util.logger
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
     * [AccountsTable] lives in the `public` schema owned by the website, so it is never created
     * here (a partial copy would get in the way of the website's migrations). Without it the link
     * lookups fail until the website has migrated this database.
     */
    override suspend fun createTables() {
        if (!AccountsTable.exists()) {
            log.atSevere().log(
                "Table %s is missing (wrong database, or the website has not migrated it yet); " +
                    "account links cannot be looked up", AccountsTable.tableName
            )
        }
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<ConnectionRpcService>(ConnectionRpcServiceImpl)
    }
}
