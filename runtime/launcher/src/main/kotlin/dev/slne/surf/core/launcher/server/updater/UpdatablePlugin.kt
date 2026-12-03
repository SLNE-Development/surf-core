package dev.slne.surf.core.launcher.server.updater

import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import java.net.URI
import java.nio.file.Path

internal const val GITHUB_ORGANIZATION = "SLNE-Development"

/** A plugin jar found in `plugins/`. */
data class UpdatablePlugin(
    val name: String,
    val currentVersion: String,
    val jarPath: Path,
    val platform: ServerPlatform? = null,
    val apiVersion: String? = null,
    val sourceUrl: String? = null
) {
    companion object {
        fun from(descriptor: PluginDescriptor, jarPath: Path) = UpdatablePlugin(
            name = descriptor.id,
            currentVersion = descriptor.version,
            jarPath = jarPath,
            platform = descriptor.platform,
            apiVersion = descriptor.apiVersion,
            sourceUrl = descriptor.sourceUrl
        )
    }
}

data class GitHubRepositoryCoordinates(
    val owner: String,
    val name: String
) {
    val fullName = "$owner/$name"

    override fun toString() = fullName

    companion object {
        /** `owner/name`, or `null` if [value] is not of that form. */
        fun parse(value: String): GitHubRepositoryCoordinates? {
            val parts = value.trim().removePrefix("https://github.com/").trimEnd('/').split('/')
            if (parts.size != 2 || parts.any { it.isBlank() || !it.matches(NAME_PATTERN) }) {
                return null
            }
            return GitHubRepositoryCoordinates(parts[0], parts[1])
        }

        private val NAME_PATTERN = Regex("[A-Za-z0-9_.-]+")
    }
}

data class PluginUpdateTarget(
    val pluginId: String,
    val repository: GitHubRepositoryCoordinates,
    val assetPrefix: String
)

/**
 * Where a plugin's releases live. In this order:
 *
 * 1. an explicit entry of the update manifest (handled by the caller);
 * 2. the GitHub URL in the plugin's descriptor (`website`/`url`), if it points to a repository of
 *    [GITHUB_ORGANIZATION]; the jars of the surf plugins do not carry one yet;
 * 3. the naming convention `surf-<name>-<platform>` -> repository `surf-<name>`, asset prefix
 *    `surf-<name>-<platform>`, plus the exceptions below.
 *
 * Ids that do not start with `surf-` are not resolved (they are not surf plugins).
 */
object PluginRepositoryMappings {
    private val repositoryNameOverrides = mapOf(
        "surf-paper-api" to "surf-api",
        "surf-skill-paper" to "surf-skills"
    )

    /** surf-api ships its plugin jars as `surf-api-<platform>-server-<version>-all.jar`. */
    private val assetPrefixOverrides = mapOf(
        "surf-paper-api" to "surf-api-paper-server",
        "surf-api-velocity" to "surf-api-velocity-server"
    )

    private val droppedSegments = setOf("server", "api")

    fun resolve(plugin: UpdatablePlugin, organization: String = GITHUB_ORGANIZATION): PluginUpdateTarget? =
        resolve(plugin.name, plugin.sourceUrl, organization)

    fun resolve(
        pluginId: String,
        sourceUrl: String?,
        organization: String = GITHUB_ORGANIZATION
    ): PluginUpdateTarget? {
        val id = pluginId.lowercase()
        val fromUrl = sourceUrl?.let { repositoryFromUrl(it, organization) }
        val derived = deriveName(id)

        val repository = fromUrl
            ?: repositoryNameOverrides[id]?.let { GitHubRepositoryCoordinates(organization, it) }
            ?: derived?.let { GitHubRepositoryCoordinates(organization, "surf-$it") }
            ?: return null

        val platform = ServerPlatform.forPluginId(id)
        val assetPrefix = assetPrefixOverrides[id]
            ?: derived?.let { name -> "surf-$name" + (platform?.let { "-${it.id}" } ?: "") }
            ?: id

        return PluginUpdateTarget(pluginId, repository, assetPrefix)
    }

    /** `https://github.com/<organization>/<repo>[/...]` -> coordinates; anything else -> `null`. */
    fun repositoryFromUrl(url: String, organization: String = GITHUB_ORGANIZATION): GitHubRepositoryCoordinates? {
        val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || !uri.host.equals("github.com", ignoreCase = true)) {
            return null
        }
        val segments = uri.path.orEmpty().split('/').filter(String::isNotBlank)
        if (segments.size < 2 || !segments[0].equals(organization, ignoreCase = true)) {
            return null
        }
        val name = segments[1].removeSuffix(".git")
        return GitHubRepositoryCoordinates.parse("$organization/$name")
    }

    /** `surf-core-paper` -> `core`; `surf-apiary-paper` -> `apiary`; `LuckPerms` -> `null`. */
    private fun deriveName(id: String): String? {
        if (!id.startsWith("surf-")) {
            return null
        }
        val segments = id.removePrefix("surf-").split('-').filter(String::isNotEmpty)
        val platformIndex = segments.indexOfFirst { segment -> ServerPlatform.entries.any { it.id == segment } }
        val base = if (platformIndex >= 0) segments.subList(0, platformIndex) else segments
        val trimmed = base.filterNot { it in droppedSegments }.ifEmpty { base }
        return trimmed.takeIf { it.isNotEmpty() }?.joinToString("-")
    }
}
