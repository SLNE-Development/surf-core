package dev.slne.surf.core.microservice.i18n

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.common.i18n.change.RedisTranslationChangeBus
import dev.slne.surf.core.core.common.i18n.change.TranslationChangeBus
import dev.slne.surf.core.core.common.i18n.rpc.TranslationsRpcService
import dev.slne.surf.core.i18n.DefaultTranslations
import dev.slne.surf.core.microservice.PlayerMicroserviceModule
import dev.slne.surf.core.microservice.PlayerSchemas
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.i18n.repository.TranslationRepository
import dev.slne.surf.core.microservice.i18n.rpc.TranslationsRpcServiceImpl
import dev.slne.surf.core.microservice.i18n.table.TranslationsTable
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import dev.slne.surf.redis.RedisApi
import java.nio.file.Path

/**
 * Owns the table `translations` (schema `surf-core`): seeds the texts every feature ships in the
 * jar on start, serves them to the clients and announces edits on the change bus. See
 * `docs/translations.md`.
 */
object TranslationsMicroserviceModule : PlayerMicroserviceModule {
    private val log = logger()

    /** The texts of the jar, language to key to text. */
    private lateinit var defaults: Map<String, Map<String, String>>

    @Volatile
    private var changeBus: TranslationChangeBus? = null

    override fun loadConfig(dataPath: Path) {
        defaults = DefaultTranslations.load(javaClass.classLoader)
    }

    /** Creates the table and inserts missing texts; never overwrites an edited text. */
    override suspend fun createTables() {
        createSchemaWithTables(PlayerSchemas.core, TranslationsTable)
        val result = TranslationRepository.seed(defaults)
        log.atInfo().log(
            "Translations: %d texts in the jar, %d inserted, %d unedited texts refreshed",
            defaults.values.sumOf { it.size }, result.inserted, result.refreshed
        )
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerRpcService<TranslationsRpcService>(
            TranslationsRpcServiceImpl(defaults) { changeBus ?: error("The translation change bus is not connected") }
        )
    }

    /** Starts announcing changes through [redisApi], which must be connected. */
    fun connectChangeBus(redisApi: RedisApi) {
        changeBus = RedisTranslationChangeBus(redisApi)
    }
}
