package dev.slne.surf.core.microservice.deathmessages

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.api.core.util.runWithFixedDelay
import dev.slne.surf.core.core.common.deathmessages.rpc.DeathRpcService
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.deathmessages.table.DeathsTable
import dev.slne.surf.core.microservice.deathmessages.table.DeathsTableMigration
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.monitoring.error.SurfErrorReporter
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import java.nio.file.Path
import java.time.OffsetDateTime
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.toJavaDuration
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch

/**
 * The deaths of the deathmessages feature. The Paper plugin used to open its own database
 * connection for them; it now reads and writes them through [DeathRpcService].
 *
 * Deaths are kept forever unless `SURF_CORE_DEATH_RETENTION` (a duration such as `90d`) is set:
 * then older deaths are deleted on start and every 6 hours.
 */
object DeathMessagesMicroserviceModule : MicroserviceModule {
    private val log = logger()

    const val RETENTION_ENV = "SURF_CORE_DEATH_RETENTION"

    /** How long deaths are kept; `null` keeps them forever (the default). */
    @Volatile
    var retention: Duration? = null
        private set

    private val cleanupScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineName("surf-core-death-retention") +
                SurfErrorReporter.coroutineHandler("deathmessages")
    )
    private var cleanupJob: Job? = null

    override fun loadConfig(dataPath: Path) {
        retention = parseRetention(System.getenv(RETENTION_ENV))
    }

    /** [value] of [RETENTION_ENV]: a positive duration, or `null` (unset, blank: keep everything). */
    fun parseRetention(value: String?): Duration? {
        val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val duration = requireNotNull(Duration.parseOrNull(text)) { "$RETENTION_ENV is no duration: $text" }
        require(duration.isPositive() && duration.isFinite()) { "$RETENTION_ENV must be positive, got $text" }
        return duration
    }

    override suspend fun createTables() {
        createSchemaWithTables(CoreSchemas.deathMessages, DeathsTable)
        DeathsTableMigration.migrate()
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<DeathRpcService>(DeathRepository)
    }

    override suspend fun start() {
        val keep = retention ?: return
        log.atInfo().log("Deaths older than %s are deleted (%s)", keep, RETENTION_ENV)
        cleanupScope.launch { deleteExpired(keep) }
        cleanupJob = cleanupScope.runWithFixedDelay(6.hours, taskName = "Death retention") { deleteExpired(keep) }
    }

    private suspend fun deleteExpired(keep: Duration) {
        val deleted = DeathRepository.deleteBefore(OffsetDateTime.now().minus(keep.toJavaDuration()))
        if (deleted > 0) log.atInfo().log("Deleted %d deaths older than %s", deleted, keep)
    }

    override suspend fun stop() {
        cleanupJob?.cancelAndJoin()
        cleanupJob = null
    }
}
