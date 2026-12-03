package dev.slne.surf.core.microservice

import com.google.auto.service.AutoService
import dev.slne.surf.core.core.common.CORE_CONNECTION_NAME
import dev.slne.surf.core.core.common.CoreSerializerModule
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.protocol.CoreInfoRpcService
import dev.slne.surf.core.microservice.chat.ChatMicroserviceModule
import dev.slne.surf.core.microservice.clan.ClanMicroserviceModule
import dev.slne.surf.core.microservice.commandcontrol.CommandControlMicroserviceModule
import dev.slne.surf.core.microservice.config.ConfigMicroserviceModule
import dev.slne.surf.core.microservice.connection.ConnectionMicroserviceModule
import dev.slne.surf.core.microservice.db.BootstrapLock
import dev.slne.surf.core.microservice.db.migration.CoreMigrations
import dev.slne.surf.core.microservice.db.migration.SchemaMigrationRunner
import dev.slne.surf.core.microservice.deathmessages.DeathMessagesMicroserviceModule
import dev.slne.surf.core.microservice.error.MicroserviceErrorReporting
import dev.slne.surf.core.microservice.friends.FriendsMicroserviceModule
import dev.slne.surf.core.microservice.i18n.TranslationsMicroserviceModule
import dev.slne.surf.core.microservice.monitoring.MicroserviceMonitoring
import dev.slne.surf.core.microservice.player.PlayerMicroserviceModule
import dev.slne.surf.core.microservice.playtime.PlaytimeMicroserviceModule
import dev.slne.surf.core.microservice.protocol.CoreInfoRpcServiceImpl
import dev.slne.surf.core.microservice.settings.SettingsMicroserviceModule
import dev.slne.surf.core.microservice.shrieker.ShriekerMicroserviceModule
import dev.slne.surf.core.microservice.transaction.TransactionMicroserviceModule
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
 * The single surf-core microservice. Hosts the player registry and history (formerly surf-core's
 * own microservice), the config store, chat, clan, transactions (accounts, currencies, balances),
 * friends, playtime, settings, shrieker and social connections on one database connection
 * (tables schema-qualified per feature, see [CoreSchemas]), one RabbitMQ connection and one Redis
 * connection, both named [CORE_CONNECTION_NAME].
 */
@AutoService(Microservice::class)
class CoreMicroservice : Microservice() {
    override val dataPath: Path = Path("config")

    init {
        // Before the database and RabbitMQ connect, so their failures are captured too.
        MicroserviceErrorReporting.install(dataPath)
    }

    private val databaseApi = DatabaseApi.create(dataPath)
    private val rabbitApi = ServerRabbitMQApi.create(
        CORE_CONNECTION_NAME,
        dataPath,
        CoreSerializerModule.module
    )

    /**
     * Creation order: the player registry first (clan joins its table for member activity), then
     * the config store, which other features read.
     */
    private val modules: List<MicroserviceModule> = listOf(
        PlayerMicroserviceModule,
        ConfigMicroserviceModule,
        TranslationsMicroserviceModule,
        SettingsMicroserviceModule,
        PlaytimeMicroserviceModule,
        ChatMicroserviceModule,
        ClanMicroserviceModule,
        TransactionMicroserviceModule,
        FriendsMicroserviceModule,
        ShriekerMicroserviceModule,
        ConnectionMicroserviceModule,
        DeathMessagesMicroserviceModule,
        CommandControlMicroserviceModule,
    )

    /**
     * Only used for the change bus ([Changes]): the microservice announces edits made through RPC
     * there, the same way a web interface would.
     */
    private val redisInstance = StandaloneRedisInstance(CORE_CONNECTION_NAME, dataPath).also { it.create() }
    private val redisApi = RedisApi.create(CORE_CONNECTION_NAME)

    override suspend fun onBootstrap(args: List<String>) {
        modules.forEach { it.loadConfig(dataPath) }

        suspendTransaction {
            BootstrapLock.withLock {
                modules.forEach { it.createTables() }
                SchemaMigrationRunner.migrate(CoreMigrations.all)
            }
        }

        MicroserviceMonitoring.registerRedis(redisApi)
        withContext(Dispatchers.IO) { redisApi.freezeAndConnect() }
        Changes.connect(redisApi)
        MicroserviceMonitoring.start(redisApi, databaseApi)

        rabbitApi.registerRpcService<CoreInfoRpcService>(CoreInfoRpcServiceImpl)
        modules.forEach { it.registerRpcServices(rabbitApi) }

        rabbitApi.freezeAndConnect()
        MicroserviceMonitoring.rabbitConnected(true)

        modules.forEach { it.start() }
    }

    override suspend fun onDisable() {
        modules.forEach { it.stop() }
        MicroserviceMonitoring.rabbitConnected(false)
        MicroserviceMonitoring.stop()
        rabbitApi.disconnect()
        Changes.disconnect()
        withContext(Dispatchers.IO) { redisApi.disconnect() }
        redisInstance.shutdown()
        databaseApi.shutdown()
        MicroserviceErrorReporting.shutdown()
    }
}
