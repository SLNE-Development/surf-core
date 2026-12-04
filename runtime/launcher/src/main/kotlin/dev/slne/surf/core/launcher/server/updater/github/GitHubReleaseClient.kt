package dev.slne.surf.core.launcher.server.updater.github

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import dev.slne.surf.core.launcher.server.updater.GitHubRepositoryCoordinates
import dev.slne.surf.core.launcher.server.updater.asset.ReleaseAsset
import java.io.IOException
import java.io.Serial
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpHeaders
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpResponse.BodySubscribers
import java.nio.channels.FileChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.Duration
import kotlin.time.toKotlinDuration
import java.util.concurrent.CompletableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.future.await
import kotlinx.coroutines.withTimeout

data class GitHubRelease(
    val tagName: String,
    val htmlUrl: String?,
    val assets: List<ReleaseAsset>
)

sealed interface LatestReleaseResult {
    data class Found(val value: GitHubRelease) : LatestReleaseResult

    /** 404: the repository does not exist, is not visible to the token, or has no such release. */
    data class NotFound(val repository: GitHubRepositoryCoordinates, val what: String) : LatestReleaseResult

    data class Failed(
        val repository: GitHubRepositoryCoordinates,
        val operation: String,
        val status: Int?,
        val message: String,
        val rateLimit: String?
    ) : LatestReleaseResult
}

class GitHubAssetDownloadException(
    val status: Int?,
    val assetName: String,
    val rateLimit: String?,
    message: String,
    cause: Throwable? = null
) : IOException(message, cause) {
    companion object {
        @Serial
        private const val serialVersionUID: Long = 8731427226239280476L
    }
}

/**
 * Awaits the HTTP exchange; on cancellation or timeout aborts it with `cancel(true)`, so the JDK
 * client stops reading the body (a plain `await()` only cancels without interrupting).
 */
internal suspend fun <T> CompletableFuture<T>.awaitAborting(): T = try {
    await()
} catch (exception: CancellationException) {
    cancel(true)
    throw exception
}

/** Parses the release JSON of the GitHub REST API (`/releases/latest`, `/releases/tags/{tag}`). */
object ReleaseJson {
    private val mapper = ObjectMapper()

    fun parse(body: ByteArray): GitHubRelease = parse(mapper.readTree(body))

    fun parse(node: JsonNode): GitHubRelease {
        val tagName = node.path("tag_name").asText("").takeIf(String::isNotBlank)
            ?: throw IOException("release JSON has no tag_name")
        val assets = node.path("assets").map { asset ->
            ReleaseAsset(
                id = asset.path("id").asLong(),
                name = asset.path("name").asText(),
                size = asset.path("size").asLong(0).takeIf { it > 0 },
                apiUri = URI(asset.path("url").asText()),
                sha256 = parseDigest(asset.path("digest").asText(""))
            )
        }
        return GitHubRelease(
            tagName = tagName,
            htmlUrl = node.path("html_url").asText("").takeIf(String::isNotBlank),
            assets = assets
        )
    }

    /** `sha256:<64 hex>` -> lower-case hex; anything else (absent, other algorithm) -> `null`. */
    fun parseDigest(digest: String): String? {
        val value = digest.trim()
        if (!value.startsWith("sha256:", ignoreCase = true)) {
            return null
        }
        return value.substringAfter(':').lowercase().takeIf { it.matches(Regex("[0-9a-f]{64}")) }
    }
}

/**
 * A small GitHub release client on the JDK HTTP client:
 *
 * - one request per release lookup (`/releases/latest` already lists the assets with size and
 *   `digest`), conditional with the ETag from [cache] (a `304` does not count against the rate
 *   limit);
 * - every request is bounded: connect timeout, [requestTimeout] per API call, [downloadTimeout]
 *   per download including the body; rate limits fail the call instead of sleeping;
 * - downloads follow redirects by hand, only over https, and send the token only to the API host.
 */
class GitHubReleaseClient(
    token: String?,
    private val cache: ReleaseCache? = null,
    private val requestTimeout: Duration = Duration.ofSeconds(20),
    private val downloadTimeout: Duration = Duration.ofMinutes(5),
    private val apiBase: URI = URI("https://api.github.com"),
    private val httpClient: HttpClient = defaultHttpClient()
) {
    private val normalizedToken = token?.trim()?.takeIf(String::isNotEmpty)

    val isAuthenticated: Boolean
        get() = normalizedToken != null

    suspend fun latestRelease(repository: GitHubRepositoryCoordinates): LatestReleaseResult =
        fetchRelease(repository, "releases/latest", "latest release")

    suspend fun releaseByTag(repository: GitHubRepositoryCoordinates, tag: String): LatestReleaseResult =
        fetchRelease(
            repository,
            "releases/tags/" + URLEncoder.encode(tag, StandardCharsets.UTF_8).replace("+", "%20"),
            "release $tag"
        )

    private suspend fun fetchRelease(
        repository: GitHubRepositoryCoordinates,
        path: String,
        what: String
    ): LatestReleaseResult {
        val uri = apiBase.resolve("/repos/${repository.owner}/${repository.name}/$path")
        val cached = cache?.get(uri.toString())
        val request = apiRequest(uri)
            .header("Accept", "application/vnd.github+json")
            .apply { cached?.etag?.let { header("If-None-Match", it) } }
            .build()

        val response = try {
            withTimeout(requestTimeout.toKotlinDuration()) {
                httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray()).awaitAborting()
            }
        } catch (exception: TimeoutCancellationException) {
            return LatestReleaseResult.Failed(repository, "fetch $what", null, "timed out after ${requestTimeout.seconds}s", null)
        } catch (exception: IOException) {
            return LatestReleaseResult.Failed(repository, "fetch $what", null, conciseMessage(exception), null)
        }

        val body = when (response.statusCode()) {
            200 -> response.body().also { body ->
                response.headers().firstValue("ETag").orElse(null)?.let { etag ->
                    cache?.put(uri.toString(), etag, body)
                }
            }

            304 -> cached?.body ?: return LatestReleaseResult.Failed(
                repository, "fetch $what", 304, "304 without a cached response", response.headers().rateLimit()
            )

            404 -> return LatestReleaseResult.NotFound(repository, what)
            else -> return LatestReleaseResult.Failed(
                repository = repository,
                operation = "fetch $what",
                status = response.statusCode(),
                message = readConciseError(response.body()),
                rateLimit = response.headers().rateLimit()
            )
        }

        return try {
            LatestReleaseResult.Found(ReleaseJson.parse(body))
        } catch (exception: Exception) {
            LatestReleaseResult.Failed(repository, "read $what", 200, conciseMessage(exception), null)
        }
    }

    /** Downloads [asset] into [target] (created or truncated) and forces it to disk. */
    suspend fun downloadAsset(asset: ReleaseAsset, target: Path) {
        var uri = asset.apiUri
        val apiAuthority = apiBase.authority
        if (!uri.authority.equals(apiAuthority, ignoreCase = true)) {
            throw GitHubAssetDownloadException(null, asset.name, null, "asset API URL does not belong to the configured GitHub API")
        }

        try {
            withTimeout(downloadTimeout.toKotlinDuration()) {
                repeat(MAX_REDIRECTS + 1) { redirectCount ->
                    requireSecureUri(uri, asset.name)
                    val request = HttpRequest.newBuilder(uri)
                        .GET()
                        .timeout(requestTimeout)
                        .header("Accept", "application/octet-stream")
                        .header("User-Agent", USER_AGENT)
                        .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
                        .apply {
                            if (normalizedToken != null && uri.authority.equals(apiAuthority, ignoreCase = true)) {
                                header("Authorization", "Bearer $normalizedToken")
                            }
                        }
                        .build()

                    val response = try {
                        httpClient.sendAsync(request, HttpResponse.BodyHandler<ByteArray> { info ->
                            if (info.statusCode() == 200) {
                                BodySubscribers.mapping(
                                    BodySubscribers.ofFile(
                                        target,
                                        StandardOpenOption.CREATE,
                                        StandardOpenOption.WRITE,
                                        StandardOpenOption.TRUNCATE_EXISTING
                                    )
                                ) { ByteArray(0) }
                            } else {
                                BodySubscribers.ofByteArray()
                            }
                        }).awaitAborting()
                    } catch (exception: IOException) {
                        throw GitHubAssetDownloadException(null, asset.name, null, "request failed: ${conciseMessage(exception)}", exception)
                    }

                    when (response.statusCode()) {
                        200 -> {
                            FileChannel.open(target, StandardOpenOption.WRITE).use { it.force(true) }
                            return@withTimeout
                        }

                        in REDIRECT_STATUSES -> {
                            if (redirectCount == MAX_REDIRECTS) {
                                throw GitHubAssetDownloadException(response.statusCode(), asset.name, response.headers().rateLimit(), "too many redirects")
                            }
                            val location = response.headers().firstValue("Location").orElse(null)
                                ?: throw GitHubAssetDownloadException(
                                    response.statusCode(), asset.name, response.headers().rateLimit(),
                                    "redirect response did not include a Location header"
                                )
                            uri = uri.resolve(location)
                        }

                        else -> throw GitHubAssetDownloadException(
                            response.statusCode(), asset.name, response.headers().rateLimit(), readConciseError(response.body())
                        )
                    }
                }
            }
        } catch (exception: TimeoutCancellationException) {
            throw GitHubAssetDownloadException(null, asset.name, null, "download timed out after ${downloadTimeout.seconds}s", exception)
        }
    }

    private fun apiRequest(uri: URI): HttpRequest.Builder = HttpRequest.newBuilder(uri)
        .GET()
        .timeout(requestTimeout)
        .header("User-Agent", USER_AGENT)
        .header("X-GitHub-Api-Version", GITHUB_API_VERSION)
        .apply { normalizedToken?.let { header("Authorization", "Bearer $it") } }

    private fun requireSecureUri(uri: URI, assetName: String) {
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) {
            throw GitHubAssetDownloadException(null, assetName, null, "refused insecure or invalid redirect target")
        }
    }

    companion object {
        private const val USER_AGENT = "surf-core-launcher"
        private const val GITHUB_API_VERSION = "2022-11-28"
        private const val MAX_REDIRECTS = 5
        private const val MAX_ERROR_BYTES = 4096
        private val REDIRECT_STATUSES = setOf(301, 302, 303, 307, 308)

        fun defaultHttpClient(): HttpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build()

        private fun HttpHeaders.rateLimit(): String? {
            val remaining = firstValue("X-RateLimit-Remaining").orElse(null) ?: return null
            val reset = firstValue("X-RateLimit-Reset").orElse("unknown")
            return "remaining=$remaining, reset=$reset"
        }

        private fun readConciseError(body: ByteArray): String {
            val content = body.copyOf(minOf(body.size, MAX_ERROR_BYTES))
                .toString(Charsets.UTF_8)
                .replace(Regex("\\s+"), " ")
                .trim()
            return when {
                content.isBlank() -> "GitHub returned an empty error response"
                content.startsWith('<') -> "GitHub returned an HTML error response"
                else -> content.take(500)
            }
        }

        internal fun conciseMessage(exception: Throwable): String = exception.message
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(500)
            ?.takeIf(String::isNotEmpty)
            ?: exception::class.simpleName.orEmpty()
    }
}
