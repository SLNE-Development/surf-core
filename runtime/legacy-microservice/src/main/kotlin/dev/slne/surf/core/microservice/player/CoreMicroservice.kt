package dev.slne.surf.core.microservice.player

import com.google.auto.service.AutoService
import dev.slne.surf.core.microservice.player.database.tables.*
import dev.slne.surf.core.microservice.player.rabbit.*
import dev.slne.surf.database.DatabaseApi
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.SchemaUtils
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.microservice.api.microservice.Microservice
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import kotlin.io.path.Path

@AutoService(Microservice::class)
class CoreMicroservice : Microservice() {
    override val dataPath = Path("config")
    private val databaseApi = DatabaseApi.create(dataPath)
    private val rabbitApi = ServerRabbitMQApi.create("surf-core", dataPath)

    override suspend fun onBootstrap(args: List<String>) {
        suspendTransaction {
            SchemaUtils.create(
                SurfPlayerIpAddressHistoriesTable,
                SurfPlayerNameHistoriesTable,
                SurfPlayersTable,
                SurfPlayerTexturesHistoriesTable,
            )
            // "surf-core".surf_player_errros of the former error codes is no longer written (codes
            // are Sentry event ids now, docs/error-reporting.md); the table stays until it is
            // dropped by hand after the cutover (docs/deployment-checklist.md).
        }

        rabbitApi.registerRequestHandler(IpAddressHistoryHandler)
        rabbitApi.registerRequestHandler(NameHistoryHandler)
        rabbitApi.registerRequestHandler(SkinHistoryHandler)
        rabbitApi.registerRequestHandler(SurfPlayerHandler)

        rabbitApi.freezeAndConnect()
    }

    override suspend fun onDisable() {
        rabbitApi.disconnect()
        databaseApi.shutdown()
    }
}