package dev.slne.surf.core.launcher.server.updater.process

import dev.slne.surf.core.launcher.api.LauncherConstants
import dev.slne.surf.core.launcher.server.CoreLauncher
import dev.slne.surf.core.launcher.server.LOG_PREFIX
import dev.slne.surf.core.launcher.server.updater.GITHUB_ORGANIZATION
import dev.slne.surf.core.launcher.server.updater.GitHubRepositoryCoordinates
import dev.slne.surf.core.launcher.server.updater.github.GitHubReleaseClient
import dev.slne.surf.core.launcher.server.updater.github.LatestReleaseResult
import dev.slne.surf.core.launcher.server.updater.github.ReleaseCache
import dev.slne.surf.core.launcher.server.updater.install.StagedUpdates
import dev.slne.surf.core.launcher.server.updater.manifest.UpdateManifest
import dev.slne.surf.core.launcher.server.updater.version.Version
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Wires the updater into the launcher:
 *
 * - [applyStagedUpdates] runs on the start path, before the server process exists, and only
 *   installs what an earlier run downloaded and verified (no network);
 * - [startBackgroundChecks] runs after the server is online: it scans `plugins/`, asks GitHub (one
 *   conditional request per repository), downloads and stages updates for the next start.
 */
object PluginUpdater {
    private val pluginsPath get() = CoreLauncher.pluginsPath
    private val stagingPath get() = pluginsPath.resolve(".staged")

    private val githubToken by lazy {
        resolveGitHubToken(
            environmentToken = System.getenv(GITHUB_TOKEN_ENVIRONMENT_VARIABLE),
            tokenFile = System.getenv(GITHUB_TOKEN_FILE_ENVIRONMENT_VARIABLE),
            warning = { message -> githubLog(message) }
        )
    }
    private val releaseCache by lazy { ReleaseCache(stagingPath.resolve("github-cache.json")) }
    private val githubClient by lazy {
        val updates = CoreLauncher.config.updates
        GitHubReleaseClient(
            token = githubToken,
            cache = releaseCache,
            requestTimeout = Duration.ofSeconds(updates.requestTimeoutSeconds.coerceAtLeast(1)),
            downloadTimeout = Duration.ofSeconds(updates.downloadTimeoutSeconds.coerceAtLeast(1))
        )
    }
    private val staging by lazy {
        StagedUpdates(
            pluginsPath = pluginsPath,
            stagingPath = stagingPath,
            backupRetention = CoreLauncher.config.updates.backupRetention.coerceAtLeast(0),
            log = { message -> updaterLog(message) },
            policy = updatePolicy(
                CoreLauncher.config.updates.manifest,
                CoreLauncher.config.updates.allowMajorUpdates
            ),
            ignoredPluginIds = CoreLauncher.config.autoUpdateIgnoredPlugins.toSet()
        )
    }
    private val scanner by lazy {
        PluginScanner(
            pluginsPath = pluginsPath,
            ignoredPluginIds = CoreLauncher.config.autoUpdateIgnoredPlugins.toSet(),
            warning = { message -> scannerLog(message) },
            diagnostic = { message -> diagnostic(message, SCANNER_COMPONENT) }
        )
    }
    private val updateService by lazy {
        PluginUpdateService(
            staging = staging,
            fetchLatestRelease = githubClient::latestRelease,
            fetchReleaseByTag = githubClient::releaseByTag,
            downloadAsset = githubClient::downloadAsset,
            serverPlatform = CoreLauncher.platform,
            allowMajorUpdates = CoreLauncher.config.updates.allowMajorUpdates,
            onStaleDropped = { pluginId -> updaterLog("Dropped the staged update of $pluginId (no longer the target)") }
        )
    }

    /** Installs the updates staged by an earlier run. Local file operations only. */
    fun applyStagedUpdates() {
        val applied = staging.applyAll()
        applied.forEach { update ->
            updaterLog(
                "Installed ${update.pluginId} ${update.version} as ${update.installedPath.fileName}" +
                        (update.backupPath?.let { " (backup: $it)" } ?: "")
            )
        }
    }

    fun startBackgroundChecks(scope: CoroutineScope): Job = scope.launch {
        val interval = CoreLauncher.config.updates.checkIntervalMinutes
        do {
            try {
                checkOnce()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                updaterLog("Update check failed: ${exception.message ?: exception::class.simpleName}")
                if (CoreLauncher.config.logGithubReleaseFetchFailures) {
                    exception.printStackTrace()
                }
            }
            if (interval <= 0) break
            delay(interval.minutes)
        } while (isActive)
    }

    private suspend fun checkOnce() {
        val started = TimeSource.Monotonic.markNow()
        val completedResults = ConcurrentLinkedQueue<PluginUpdateResult>()
        var checkedPluginCount = 0

        try {
            val manifestSource = CoreLauncher.config.updates.manifest.trim()
            val manifest = if (manifestSource.isNotEmpty()) {
                try {
                    UpdateManifest.load(manifestSource, Duration.ofSeconds(CoreLauncher.config.updates.requestTimeoutSeconds))
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    // A configured manifest is the network's desired state: never fall back to "latest".
                    updaterLog("Could not load the manifest $manifestSource, no updates this time: ${exception.message}")
                    // Without the manifest nothing is confirmed as a target: install nothing.
                    staging.discardAllExcept(emptySet()).forEach { pluginId ->
                        updaterLog("Dropped the staged update of $pluginId (manifest not available)")
                    }
                    return
                }
            } else {
                null
            }

            val scan = scanner.scan()
            val plugins = scan.plugins
            checkedPluginCount = plugins.size
            updaterLog(
                "Checking updates for ${plugins.size} plugins " +
                        (if (manifest != null) "against the manifest" else "against the latest releases") +
                        (if (githubClient.isAuthenticated) "" else " (no GitHub token: public repositories only)")
            )
            updateService.update(plugins, manifest, scan.heldBack) { result ->
                completedResults += result
                logResult(result)
            }
        } finally {
            runCatching { releaseCache.persist() }
                .onFailure { diagnostic("Could not persist the GitHub cache: ${it.message}") }

            val summary = PluginUpdateSummary.from(
                checkedPluginCount = checkedPluginCount,
                results = completedResults,
                durationMs = started.elapsedNow().inWholeMilliseconds
            )
            updaterLog(
                "Summary: checked=${summary.checkedPluginCount}, staged=${summary.stagedCount}, " +
                        "up-to-date=${summary.upToDateCount}, skipped=${summary.skippedCount}, " +
                        "failed=${summary.failedCount}, duration=${summary.durationMs}ms"
            )
        }
    }

    suspend fun checkForCoreLauncherUpdate() {
        val currentVersionText = LauncherConstants::class.java.`package`?.implementationVersion
            ?: return
        val currentVersion = Version.parse(currentVersionText)
        if (currentVersion == null) {
            diagnostic("Installed launcher version '$currentVersionText' is malformed", GITHUB_COMPONENT)
            return
        }

        when (val result = githubClient.latestRelease(CORE_REPOSITORY)) {
            is LatestReleaseResult.Found -> {
                val latestVersion = Version.parse(result.value.tagName)
                if (latestVersion == null) {
                    diagnostic("Core launcher release tag '${result.value.tagName}' is malformed", GITHUB_COMPONENT)
                    return
                }
                if (!latestVersion.isSameLine(currentVersion) || latestVersion <= currentVersion) {
                    return
                }

                githubLog("*".repeat(80))
                githubLog(
                    "A new CoreLauncher version is available " +
                            "(${currentVersion.normalized} -> ${latestVersion.normalized})"
                )
                result.value.htmlUrl?.let { githubLog("Release: $it") }
                githubLog("*".repeat(80))
            }

            is LatestReleaseResult.NotFound -> diagnostic(
                "Core repository or its latest release was not found",
                GITHUB_COMPONENT
            )

            is LatestReleaseResult.Failed -> diagnostic(
                buildString {
                    append("Core update check failed: repository=${result.repository}, operation=${result.operation}")
                    result.status?.let { append(", http=$it") }
                    append(", message=${result.message}")
                    result.rateLimit?.let { append(", rate-limit=$it") }
                },
                GITHUB_COMPONENT
            )
        }
    }

    /**
     * `personal-access-token` in `core-launcher-config.yml` is no longer read: the file lies in the
     * server folder (panel file manager, SFTP, backups). Must run before the config is loaded.
     */
    fun warnAboutLegacyTokenInConfig(configFile: Path = Path.of("core-launcher-config.yml")) {
        if (hasLegacyTokenInConfig(configFile)) {
            githubLog(
                "personal-access-token in $configFile is ignored; remove it from the file and " +
                        "set $GITHUB_TOKEN_ENVIRONMENT_VARIABLE or $GITHUB_TOKEN_FILE_ENVIRONMENT_VARIABLE instead"
            )
        }
    }

    private fun logResult(result: PluginUpdateResult) {
        when (result) {
            is PluginUpdateResult.UpToDate -> updaterLog("${result.pluginId} is current at ${result.version}")

            is PluginUpdateResult.Staged -> updaterLog(
                "Staged ${result.pluginId} ${result.previousVersion ?: "(new)"} -> ${result.stagedVersion}; " +
                        "installed on the next start"
            )

            is PluginUpdateResult.Skipped -> if (result.reason == SkipReason.NO_REPOSITORY) {
                diagnostic("Skipped ${result.pluginId}: ${result.message}")
            } else {
                updaterLog("Skipped ${result.pluginId}: ${result.message}")
            }

            is PluginUpdateResult.Failed -> {
                updaterLog(
                    buildString {
                        append("Failed ${result.pluginId}: operation=${result.operation}")
                        result.repository?.let { append(", repository=$it") }
                        result.status?.let { append(", http=$it") }
                        result.assetName?.let { append(", asset=$it") }
                        append(", message=${result.message}")
                        result.rateLimit?.let { append(", rate-limit=$it") }
                    }
                )
                if (CoreLauncher.config.logGithubReleaseFetchFailures) {
                    result.cause?.printStackTrace()
                }
            }
        }
    }

    private fun updaterLog(message: String) = println("$LOG_PREFIX $UPDATER_COMPONENT $message")

    private fun githubLog(message: String) = println("$LOG_PREFIX $GITHUB_COMPONENT $message")

    private fun scannerLog(message: String) = println("$LOG_PREFIX $SCANNER_COMPONENT $message")

    private fun diagnostic(message: String, component: String = UPDATER_COMPONENT) {
        if (CoreLauncher.config.logGithubReleaseFetchFailures) {
            println("$LOG_PREFIX $component $message")
        }
    }

    private val CORE_REPOSITORY = GitHubRepositoryCoordinates(GITHUB_ORGANIZATION, "surf-core")
    private const val GITHUB_TOKEN_ENVIRONMENT_VARIABLE = "SURF_GITHUB_TOKEN"
    private const val GITHUB_TOKEN_FILE_ENVIRONMENT_VARIABLE = "SURF_GITHUB_TOKEN_FILE"
    private const val UPDATER_COMPONENT = "(Updater)"
    private const val GITHUB_COMPONENT = "(GitHub)"
    private const val SCANNER_COMPONENT = "(Scanner)"
}

/**
 * The GitHub token: `SURF_GITHUB_TOKEN`, else the content of the file named by
 * `SURF_GITHUB_TOKEN_FILE` (keep it outside the server folder, mode 0600). `null` means
 * unauthenticated requests, which work for public repositories.
 */
internal fun resolveGitHubToken(
    environmentToken: String?,
    tokenFile: String?,
    warning: (String) -> Unit = {}
): String? {
    environmentToken?.trim()?.takeIf(String::isNotEmpty)?.let { return it }

    val path = tokenFile?.trim()?.takeIf(String::isNotEmpty)?.let(Path::of) ?: return null
    return try {
        Files.readString(path).trim().takeIf(String::isNotEmpty)
            ?: null.also { warning("GitHub token file $path is empty") }
    } catch (exception: Exception) {
        warning("Could not read the GitHub token file $path: ${exception.message ?: exception::class.simpleName}")
        null
    }
}

/**
 * Identifies the update configuration a staged update was decided under; a staged update is only
 * installed under the same one (see [StagedUpdates]).
 */
internal fun updatePolicy(manifestSource: String, allowMajorUpdates: Boolean): String {
    val manifest = manifestSource.trim()
    return if (manifest.isNotEmpty()) "manifest:$manifest" else "latest:allow-major-updates=$allowMajorUpdates"
}

internal fun hasLegacyTokenInConfig(configFile: Path): Boolean {
    if (!Files.isRegularFile(configFile)) {
        return false
    }
    return runCatching {
        Files.readAllLines(configFile).any { line ->
            val trimmed = line.trim()
            (trimmed.startsWith("personal-access-token:") || trimmed.startsWith("personalAccessToken:")) &&
                    trimmed.substringAfter(':').trim().trim('"', '\'').isNotEmpty()
        }
    }.getOrDefault(false)
}
