package dev.slne.surf.core.velocity.connection.config

import dev.slne.surf.api.core.util.logger
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readLines

const val CONNECTION_FEATURE = "connection"

/**
 * The connection feature's config in the config store (feature `connection`). The former
 * `config.yml` is migrated once, without its credentials (see [ConnectionSecrets]).
 */
class SocialConfigManager private constructor(private val stored: StoredConfig<SocialConfig>) {

    val config: SocialConfig get() = stored.value

    suspend fun reload() {
        ConfigStore.reloadFeature(CONNECTION_FEATURE)
    }

    companion object {
        suspend fun load(dataPath: Path): SocialConfigManager {
            val legacyFile = dataPath.resolve("config.yml")
            ConnectionSecrets.warnAboutLegacy(legacyFile)
            return SocialConfigManager(ConfigStore.register(CONNECTION_FEATURE, legacyFile = legacyFile))
        }
    }
}

/**
 * The connection feature's credentials, read from environment variables
 * `SURF_CORE_CONNECTION_<NAME>`; they never go into the config store.
 */
object ConnectionSecrets {
    private val log = logger()

    const val MINECRAFT_AUTH_TOKEN = "SURF_CORE_CONNECTION_MINECRAFT_AUTH_TOKEN"

    /** The bearer token of the CastCrafter auth service's Minecraft link endpoint. */
    val minecraftAuthToken: String get() = System.getenv(MINECRAFT_AUTH_TOKEN).orEmpty()

    /**
     * Logs which credentials are missing from the environment, pointing at the former
     * `config.yml` that held them (it is renamed to `*.migrated` by the migration).
     */
    fun warnAboutLegacy(legacyFile: Path) {
        if (minecraftAuthToken.isNotEmpty()) return
        // A plain text check: loading the file with Configurate could rewrite it before it is migrated.
        val legacyHasToken = try {
            legacyFile.exists() && legacyFile.readLines().any { line ->
                val value = line.substringAfter("minecraft-auth-token:", missingDelimiterValue = "").trim()
                value.isNotEmpty() && value != "\"\"" && value != "''"
            }
        } catch (e: Exception) {
            false
        }
        if (legacyHasToken) {
            log.atSevere().log(
                "%s holds the Minecraft auth token, which is no longer read from files: set the environment variable %s",
                legacyFile, MINECRAFT_AUTH_TOKEN
            )
        } else {
            log.atWarning().log("%s is not set, /link <code> will fail", MINECRAFT_AUTH_TOKEN)
        }
    }
}
