package dev.slne.surf.core.microservice

import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import java.nio.file.Path

/**
 * One feature hosted by [CoreMicroservice].
 *
 * The microservice drives every module through the same lifecycle: [loadConfig] for all modules,
 * then [createTables] for all modules, then the versioned schema migrations
 * ([dev.slne.surf.core.microservice.db.migration.CoreMigrations]), then [registerRpcServices] for
 * all modules, before RabbitMQ connects. Table creation and migrations run in one bootstrap
 * transaction under [dev.slne.surf.core.microservice.db.BootstrapLock], but they are **not
 * atomic**: `SchemaUtils.create` commits on its own, so a failure leaves the earlier modules'
 * tables in place. Everything in [createTables] must therefore be idempotent. Once RabbitMQ is connected, [start] runs for all modules;
 * on shutdown [stop] runs for all modules before RabbitMQ disconnects.
 */
interface MicroserviceModule {
    /** Loads the module's configuration from [dataPath]. Runs before the database is touched. */
    fun loadConfig(dataPath: Path) = Unit

    /**
     * Creates the module's schema and missing tables (and runs idempotent legacy repairs). Runs in
     * the bootstrap transaction, which `SchemaUtils` commits along the way, so it must be safe to
     * repeat after a failed start. Changes to existing tables (columns, indexes, constraints) do
     * not belong here: add a versioned migration instead, see `docs/schema-migrations.md`.
     */
    suspend fun createTables()

    /** Registers the module's RPC services. Runs before RabbitMQ connects. */
    fun registerRpcServices(rabbit: ServerRabbitMQApi) = Unit

    /** Starts the module's background jobs. Runs once RabbitMQ is connected. */
    suspend fun start() = Unit

    /** Stops what [start] started. Runs on shutdown, before RabbitMQ disconnects. */
    suspend fun stop() = Unit
}
