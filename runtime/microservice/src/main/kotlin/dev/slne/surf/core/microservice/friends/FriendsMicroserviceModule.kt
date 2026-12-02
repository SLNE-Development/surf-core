package dev.slne.surf.core.microservice.friends

import dev.slne.surf.core.core.common.friends.rpc.FriendsRpcService
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.core.microservice.friends.config.FriendsConfig
import dev.slne.surf.core.microservice.friends.cooldown.FriendRequestCooldowns
import dev.slne.surf.core.microservice.friends.db.table.FriendRequestCooldownsTable
import dev.slne.surf.core.microservice.friends.db.table.FriendRequestsTable
import dev.slne.surf.core.microservice.friends.db.table.FriendshipsTable
import dev.slne.surf.core.microservice.friends.rpc.FriendsRpcServiceImpl
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import java.nio.file.Path

object FriendsMicroserviceModule : MicroserviceModule {
    override fun loadConfig(dataPath: Path) {
        FriendsConfig.load()
    }

    /** Also drops stale cooldowns, so their table does not grow forever. */
    override suspend fun createTables() {
        createSchemaWithTables(
            CoreSchemas.friends,
            FriendRequestsTable,
            FriendshipsTable,
            FriendRequestCooldownsTable
        )
        FriendRequestCooldowns.deleteStale()
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<FriendsRpcService>(FriendsRpcServiceImpl)
    }
}
