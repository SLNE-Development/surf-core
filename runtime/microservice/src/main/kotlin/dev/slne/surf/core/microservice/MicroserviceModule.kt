package dev.slne.surf.core.microservice

import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import java.nio.file.Path

/**
 * One feature hosted by [CoreMicroservice].
 *
 * The microservice drives every module through the same lifecycle: [loadConfig] for all modules,
 * then [createTables] for all modules inside one shared transaction, then [registerRpcServices] for
 * all modules, before RabbitMQ connects. Once RabbitMQ is connected, [start] runs for all modules;
 * on shutdown [stop] runs for all modules before RabbitMQ disconnects.
 */
interface MicroserviceModule {
    /** Loads the module's configuration from [dataPath]. Runs before the database is touched. */
    fun loadConfig(dataPath: Path) = Unit

    /** Creates the module's schema and tables. Runs inside the shared bootstrap transaction. */
    suspend fun createTables()

    /** Registers the module's RPC services. Runs before RabbitMQ connects. */
    fun registerRpcServices(rabbit: ServerRabbitMQApi) = Unit

    /** Starts the module's background jobs. Runs once RabbitMQ is connected. */
    suspend fun start() = Unit

    /** Stops what [start] started. Runs on shutdown, before RabbitMQ disconnects. */
    suspend fun stop() = Unit
}
