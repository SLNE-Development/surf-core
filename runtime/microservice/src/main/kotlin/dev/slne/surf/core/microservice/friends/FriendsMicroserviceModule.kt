package dev.slne.surf.core.microservice.friends

import dev.slne.surf.api.core.util.runWithFixedDelay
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
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import java.nio.file.Path
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin

object FriendsMicroserviceModule : MicroserviceModule {
    private val cleanupScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineName("surf-core-friends-cleanup") +
                SurfErrorReporter.coroutineHandler("friends")
    )
    private var cleanupJob: Job? = null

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

    /**
     * Drops stale cooldowns every hour as well, so a long-running microservice does not keep them
     * until its next start. Failures are reported and retried with the next run.
     */
    override suspend fun start() {
        cleanupJob = cleanupScope.runWithFixedDelay(1.hours, taskName = "Friend request cooldown cleanup") {
            FriendRequestCooldowns.deleteStale()
        }
    }

    override suspend fun stop() {
        cleanupJob?.cancelAndJoin()
        cleanupJob = null
    }
}
