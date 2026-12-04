package dev.slne.surf.core.microservice.i18n

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.common.change.ChangeTypes
import dev.slne.surf.core.core.common.change.Changes
import dev.slne.surf.core.core.common.i18n.rpc.TranslationsRpcService
import dev.slne.surf.core.i18n.DefaultTranslations
import dev.slne.surf.core.microservice.CoreSchemas
import dev.slne.surf.core.microservice.MicroserviceModule
import dev.slne.surf.core.microservice.createSchemaWithTables
import dev.slne.surf.core.microservice.error.registerReportedRpcService
import dev.slne.surf.core.microservice.i18n.repository.TranslationRepository
import dev.slne.surf.core.microservice.i18n.rpc.TranslationsRpcServiceImpl
import dev.slne.surf.core.microservice.i18n.table.TranslationsTable
import dev.slne.surf.rabbitmq.api.ServerRabbitMQApi
import java.nio.file.Path
import kotlinx.serialization.json.JsonObject

/**
 * Owns the table `translations` (schema `surf-core`): seeds the texts every feature ships in the
 * jar on start (and announces what seeding changed once the change bus is connected, so running
 * servers pick it up), serves them to the clients and announces edits as `translation` changes on
 * the change bus. See `docs/translations.md`.
 */
object TranslationsMicroserviceModule : MicroserviceModule {
    private val log = logger()

    /** The texts of the jar, language to key to text. */
    private lateinit var defaults: Map<String, Map<String, String>>

    /** The keys seeding inserted or refreshed on this start, language to keys; announced in [start]. */
    private var seeded: Map<String, List<String>> = emptyMap()

    /** Above this many changed keys a language is announced as a whole (one reload instead of a huge key list). */
    private const val MAX_ANNOUNCED_KEYS = 200

    override fun loadConfig(dataPath: Path) {
        defaults = DefaultTranslations.load(javaClass.classLoader)
    }

    /** Creates the table and inserts missing texts; never overwrites an edited text. */
    override suspend fun createTables() {
        createSchemaWithTables(CoreSchemas.core, TranslationsTable)
        val result = TranslationRepository.seed(defaults)
        seeded = result.changedKeys
        warnDrifted(result.drifted)
        log.atInfo().log(
            "Translations: %d texts in the jar, %d inserted, %d unedited texts refreshed",
            defaults.values.sumOf { it.size }, result.inserted, result.refreshed
        )
    }

    override fun registerRpcServices(rabbit: ServerRabbitMQApi) {
        rabbit.registerReportedRpcService<TranslationsRpcService>(TranslationsRpcServiceImpl(defaults))
    }

    /**
     * Logs the edited texts whose placeholders no longer match their (new) default: they are
     * never overwritten, so somebody has to look at them.
     */
    internal fun warnDrifted(drifted: List<TranslationRepository.SeedText>) {
        for ((language, key, default) in drifted) {
            log.atWarning().log(
                "The edited text of %s (%s) uses other placeholders than its default '%s'; check it with /surfcore i18n set",
                key, language, default
            )
        }
    }

    /** [createTables] runs before the change bus connects, so the seeded texts are announced here. */
    override suspend fun start() {
        seedChanges(seeded).forEach { Changes.publish(it) }
        seeded = emptyMap()
    }

    /**
     * The `translation` changes announcing [changedKeys] (language to keys): one per language, as
     * a whole language above [MAX_ANNOUNCED_KEYS] keys.
     */
    internal fun seedChanges(changedKeys: Map<String, List<String>>): List<JsonObject> =
        changedKeys.filterValues { it.isNotEmpty() }.map { (language, keys) ->
            ChangeTypes.translation(language, keys.takeIf { it.size <= MAX_ANNOUNCED_KEYS })
        }
}
