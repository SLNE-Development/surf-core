package dev.slne.surf.core.launcher.server.updater.manifest

import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import dev.slne.surf.core.launcher.server.updater.GitHubRepositoryCoordinates
import dev.slne.surf.core.launcher.server.updater.version.Version
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import kotlin.time.toKotlinDuration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor

/**
 * The network's desired plugin versions (YAML or JSON), see `docs/launcher.md`:
 *
 * ```yaml
 * plugins:
 *   surf-core-paper:
 *     version: 3.0.10
 *     sha256: 9f2c…            # optional; else the release's digest is checked
 *     repository: SLNE-Development/surf-core   # optional; else descriptor URL / naming
 *     asset: surf-core-paper-3.0.10-all.jar    # optional; else matched by name and tag
 *     tag: v3.0.10             # optional; else v<version>, then <version>
 *     platform: paper          # optional; set: installed when missing on that platform
 *   surf-redis-paper: 1.12.1   # short form: version only
 * ```
 *
 * With a manifest the launcher installs exactly these versions (also older ones, i.e. rollbacks)
 * and leaves plugins that are not listed alone. A rollout is a change of this file.
 */
data class UpdateManifest(val entries: Map<String, ManifestEntry>) {
    fun entry(pluginId: String): ManifestEntry? = entries[pluginId.lowercase()]

    companion object {
        fun parse(text: String): UpdateManifest {
            val root = Yaml(SafeConstructor(LoaderOptions())).load<Any?>(text) as? Map<*, *>
                ?: throw IOException("manifest is empty or not a map")
            val plugins = root["plugins"] as? Map<*, *>
                ?: throw IOException("manifest has no 'plugins' map")

            val entries = plugins.entries.associate { (key, value) ->
                val id = key?.toString()?.trim()?.takeIf(String::isNotEmpty)
                    ?: throw IOException("manifest entry without plugin id")
                id.lowercase() to parseEntry(id, value)
            }
            return UpdateManifest(entries)
        }

        private fun parseEntry(id: String, value: Any?): ManifestEntry {
            val data = value as? Map<*, *> ?: mapOf("version" to value)
            fun text(key: String) = data[key]?.toString()?.trim()?.takeIf(String::isNotEmpty)

            val versionText = text("version") ?: throw IOException("$id: no version")
            val version = Version.parse(versionText) ?: throw IOException("$id: malformed version '$versionText'")
            val sha256 = text("sha256")?.lowercase()?.removePrefix("sha256:")?.also {
                if (!it.matches(Regex("[0-9a-f]{64}"))) throw IOException("$id: sha256 must be 64 hex characters")
            }
            val repository = text("repository")?.let {
                GitHubRepositoryCoordinates.parse(it) ?: throw IOException("$id: repository must be owner/name")
            }
            val asset = text("asset")?.also {
                if ('/' in it || '\\' in it) throw IOException("$id: asset must be a file name")
            }
            val platform = text("platform")?.let {
                ServerPlatform.byId(it) ?: throw IOException("$id: unknown platform '$it'")
            }

            return ManifestEntry(
                pluginId = id,
                versionText = versionText,
                version = version,
                sha256 = sha256,
                repository = repository,
                asset = asset,
                tag = text("tag"),
                platform = platform
            )
        }

        /** Loads [source]: an `https://` URL (fetched without credentials) or a file path. */
        suspend fun load(
            source: String,
            timeout: Duration,
            httpClient: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL).build()
        ): UpdateManifest {
            val trimmed = source.trim()
            val text = if (trimmed.startsWith("https://", ignoreCase = true)) {
                val request = HttpRequest.newBuilder(URI(trimmed)).GET().timeout(timeout)
                    .header("User-Agent", "surf-core-launcher").build()
                val response = withTimeout(timeout.toKotlinDuration()) {
                    httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await()
                }
                if (response.statusCode() != 200) {
                    throw IOException("manifest $trimmed answered HTTP ${response.statusCode()}")
                }
                response.body()
            } else if (trimmed.startsWith("http://", ignoreCase = true)) {
                throw IOException("manifest URLs must use https")
            } else {
                withContext(Dispatchers.IO) { Files.readString(Path.of(trimmed)) }
            }
            return parse(text)
        }
    }
}

data class ManifestEntry(
    val pluginId: String,
    val versionText: String,
    val version: Version,
    val sha256: String?,
    val repository: GitHubRepositoryCoordinates?,
    val asset: String?,
    val tag: String?,
    val platform: ServerPlatform?
) {
    /** Release tags to try, in order. */
    val candidateTags: List<String>
        get() = tag?.let(::listOf) ?: listOf("v$versionText", versionText).distinct()
}
