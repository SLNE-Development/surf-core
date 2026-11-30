package dev.slne.surf.core.microservice

import com.google.auto.service.AutoService
import dev.slne.surf.core.core.common.PLAYER_CONNECTION_NAME
import dev.slne.surf.core.core.common.PlayerSerializerModule
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.microservice.chat.ChatMicroserviceModule
import dev.slne.surf.core.microservice.clan.ClanMicroserviceModule
import dev.slne.surf.core.microservice.config.ConfigMicroserviceModule
import dev.slne.surf.core.microservice.connection.ConnectionMicroserviceModule
import dev.slne.surf.core.microservice.deathmessages.DeathMessagesMicroserviceModule
import dev.slne.surf.core.microservice.error.MicroserviceErrorReporting
import dev.slne.surf.core.microservice.friends.FriendsMicroserviceModule
import dev.slne.surf.core.microservice.i18n.TranslationsMicroserviceModule
import dev.slne.surf.core.microservice.playtime.PlaytimeMicroserviceModule
import dev.slne.surf.core.microservice.settings.SettingsMicroserviceModule
import dev.slne.surf.core.microservice.shrieker.ShriekerMicroserviceModule
import dev.slne.surf.database.DatabaseApi
import dev.slne.surf.database.libs.org.jetbrains.exposed.v1.r2dbc.transactions.suspendTransaction
import dev.slne.surf.microservice.api.microservice.Microservice
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import dev.slne.surf.redis.RedisApi
import dev.slne.surf.redis.StandaloneRedisInstance
import java.nio.file.Path
import kotlin.io.path.Path
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The single surf-player microservice. Hosts chat, clan, friends, shrieker and social connections
 * on one database connection and one RabbitMQ connection named [PLAYER_CONNECTION_NAME].
 */
@AutoService(Microservice::class)
class PlayerMicroservice : Microservice() {
    override val dataPath: Path = Path("config")

    init {
        // Before the database and RabbitMQ connect, so their failures are captured too.
        MicroserviceErrorReporting.install(dataPath)
    }

    private val databaseApi = DatabaseApi.create(dataPath)
    private val rabbitApi = ServerRabbitMQApi.create(
        PLAYER_CONNECTION_NAME,
        dataPath,
        PlayerSerializerModule.module
    )

    private val modules: List<PlayerMicroserviceModule> = listOf(
        ConfigMicroserviceModule,
        TranslationsMicroserviceModule,
        SettingsMicroserviceModule,
        PlaytimeMicroserviceModule,
        ChatMicroserviceModule,
        ClanMicroserviceModule,
        FriendsMicroserviceModule,
        ShriekerMicroserviceModule,
        ConnectionMicroserviceModule,
        DeathMessagesMicroserviceModule,
    )

    /**
     * Only used for the change bus ([Changes]): the microservice announces edits made through RPC
     * there, the same way a web interface would.
     */
    private val redisInstance = StandaloneRedisInstance(PLAYER_CONNECTION_NAME, dataPath).also { it.create() }
    private val redisApi = RedisApi.create(PLAYER_CONNECTION_NAME)

    override suspend fun onBootstrap(args: List<String>) {
        modules.forEach { it.loadConfig(dataPath) }

        suspendTransaction {
            modules.forEach { it.createTables() }
        }

        withContext(Dispatchers.IO) { redisApi.freezeAndConnect() }
        Changes.connect(redisApi)

        modules.forEach { it.registerRpcServices(rabbitApi) }

        rabbitApi.freezeAndConnect()
    }

    override suspend fun onDisable() {
        rabbitApi.disconnect()
        Changes.disconnect()
        withContext(Dispatchers.IO) { redisApi.disconnect() }
        redisInstance.shutdown()
        databaseApi.shutdown()
        MicroserviceErrorReporting.shutdown()
    }
}
