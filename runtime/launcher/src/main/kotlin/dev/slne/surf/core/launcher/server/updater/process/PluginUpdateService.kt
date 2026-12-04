package dev.slne.surf.core.launcher.server.updater.process

import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import dev.slne.surf.core.launcher.server.updater.GitHubRepositoryCoordinates
import dev.slne.surf.core.launcher.server.updater.PluginRepositoryMappings
import dev.slne.surf.core.launcher.server.updater.UpdatablePlugin
import dev.slne.surf.core.launcher.server.updater.asset.AssetSelectionResult
import dev.slne.surf.core.launcher.server.updater.asset.PluginAssetSelector
import dev.slne.surf.core.launcher.server.updater.asset.ReleaseAsset
import dev.slne.surf.core.launcher.server.updater.github.GitHubAssetDownloadException
import dev.slne.surf.core.launcher.server.updater.github.GitHubRelease
import dev.slne.surf.core.launcher.server.updater.github.LatestReleaseResult
import dev.slne.surf.core.launcher.server.updater.install.PluginInstallationException
import dev.slne.surf.core.launcher.server.updater.install.StagedUpdates
import dev.slne.surf.core.launcher.server.updater.install.StagingRequest
import dev.slne.surf.core.launcher.server.updater.manifest.ManifestEntry
import dev.slne.surf.core.launcher.server.updater.manifest.UpdateManifest
import dev.slne.surf.core.launcher.server.updater.version.Version
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** What the "latest release" policy (no manifest) makes of an installed and a released version. */
sealed interface LatestDecision {
    data object UpToDate : LatestDecision
    data object Update : LatestDecision
    data class Skip(val reason: SkipReason, val message: String) : LatestDecision

    companion object {
        /**
         * Only a newer version of the same Minecraft line and, unless [allowMajorUpdates], the same
         * major version is installed; everything else needs the manifest.
         */
        fun decide(current: Version, latest: Version, allowMajorUpdates: Boolean): LatestDecision = when {
            !latest.isSameLine(current) -> Skip(
                SkipReason.OTHER_MINECRAFT_LINE,
                "latest release $latest is for Minecraft ${latest.line ?: "(no line)"}, installed $current " +
                        "for ${current.line ?: "(no line)"}; pin the version in the manifest"
            )

            latest <= current -> UpToDate
            !allowMajorUpdates && latest.major != current.major -> Skip(
                SkipReason.MAJOR_UPDATE,
                "latest release $latest is a new major version (installed $current); " +
                        "pin it in the manifest or set updates.allow-major-updates"
            )

            else -> Update
        }
    }
}

/**
 * Finds, downloads, verifies and stages plugin updates; nothing here touches the installed jars
 * (that happens on the next start, see [StagedUpdates.applyAll]).
 *
 * - With an [UpdateManifest]: every listed plugin is brought to exactly the listed version (also
 *   downgrades); listed plugins with a matching `platform` are installed when missing; plugins not
 *   listed are left alone, and so are the [held back][update] ids (ignore list, or installed in
 *   more than one jar): they are neither updated nor installed as a second jar.
 * - Without: the newest release of the plugin's repository, within the installed Minecraft line and
 *   major version ([LatestDecision]); the new jar must carry the installed `api-version`.
 */
class PluginUpdateService(
    private val staging: StagedUpdates,
    private val fetchLatestRelease: suspend (GitHubRepositoryCoordinates) -> LatestReleaseResult,
    private val fetchReleaseByTag: suspend (GitHubRepositoryCoordinates, String) -> LatestReleaseResult,
    private val downloadAsset: suspend (ReleaseAsset, Path) -> Unit,
    private val serverPlatform: ServerPlatform?,
    private val allowMajorUpdates: Boolean = false,
    maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY,
    private val onStaleDropped: (String) -> Unit = {}
) {
    private val concurrency = Semaphore(maxConcurrency)

    init {
        require(maxConcurrency > 0) { "Update concurrency must be positive" }
    }

    /**
     * @param heldBack plugin ids (any case) that must not be touched: `auto-update-ignored-plugins`
     *   and ids installed in more than one jar ([PluginScanner.Scan.heldBack]).
     */
    suspend fun update(
        plugins: List<UpdatablePlugin>,
        manifest: UpdateManifest?,
        heldBack: Set<String> = emptySet(),
        onResult: (PluginUpdateResult) -> Unit = {}
    ): List<PluginUpdateResult> = if (manifest != null) {
        updateFromManifest(plugins, manifest, heldBack.map { it.lowercase() }.toSet(), onResult)
    } else {
        updateToLatest(plugins, onResult)
    }

    // --- latest release -------------------------------------------------------------------------

    private suspend fun updateToLatest(
        plugins: List<UpdatablePlugin>,
        onResult: (PluginUpdateResult) -> Unit
    ): List<PluginUpdateResult> {
        val initial = mutableListOf<PluginUpdateResult>()
        val active = plugins.mapNotNull { plugin ->
            val current = Version.parse(plugin.currentVersion)
            val target = PluginRepositoryMappings.resolve(plugin)
            val skip = when {
                target == null -> PluginUpdateResult.Skipped(
                    plugin.name, SkipReason.NO_REPOSITORY, "not a surf plugin, no repository known"
                )

                current == null -> PluginUpdateResult.Skipped(
                    plugin.name, SkipReason.MALFORMED_CURRENT_VERSION,
                    "installed version '${plugin.currentVersion}' is malformed"
                )

                else -> null
            }
            if (skip != null) {
                initial += skip.also(onResult)
                null
            } else {
                Triple(plugin, checkNotNull(target), checkNotNull(current))
            }
        }
        dropStaleExcept(active.map { it.first.name })

        val results = supervisorScope {
            active.groupBy { it.second.repository }
                .map { (repository, entries) ->
                    async(Dispatchers.IO) {
                        concurrency.withPermit {
                            guarded(entries.map { it.first.name }, repository, onResult) {
                                when (val result = fetchLatestRelease(repository)) {
                                    is LatestReleaseResult.Found -> entries.map { (plugin, target, current) ->
                                        guardedSingle(plugin.name, repository, onResult) {
                                            updateToRelease(plugin, target.assetPrefix, current, result.value)
                                        }
                                    }

                                    else -> entries.map { releaseFailure(it.first.name, result).also(onResult) }
                                }
                            }
                        }
                    }
                }
                .awaitAll()
                .flatten()
        }
        return initial + results
    }

    private suspend fun updateToRelease(
        plugin: UpdatablePlugin,
        assetPrefix: String,
        current: Version,
        release: GitHubRelease
    ): PluginUpdateResult {
        val latest = Version.parse(release.tagName) ?: return PluginUpdateResult.Skipped(
            plugin.name, SkipReason.MALFORMED_RELEASE_VERSION, "release tag '${release.tagName}' is malformed"
        )

        when (val decision = LatestDecision.decide(current, latest, allowMajorUpdates)) {
            LatestDecision.UpToDate -> {
                dropStale(plugin.name, null)
                return PluginUpdateResult.UpToDate(plugin.name, current.normalized)
            }

            is LatestDecision.Skip -> {
                dropStale(plugin.name, null)
                return PluginUpdateResult.Skipped(plugin.name, decision.reason, decision.message)
            }

            LatestDecision.Update -> dropStale(plugin.name, latest)
        }

        return stage(
            pluginId = plugin.name,
            installed = plugin,
            version = latest,
            release = release,
            assetPrefix = assetPrefix,
            explicitAsset = null,
            request = StagingRequest(
                pluginId = plugin.name,
                version = latest,
                replaces = plugin.jarPath,
                expectedPlatform = plugin.platform,
                expectedApiVersion = plugin.apiVersion,
                expectedSha256 = null
            )
        )
    }

    // --- manifest -------------------------------------------------------------------------------

    private suspend fun updateFromManifest(
        plugins: List<UpdatablePlugin>,
        manifest: UpdateManifest,
        heldBack: Set<String>,
        onResult: (PluginUpdateResult) -> Unit
    ): List<PluginUpdateResult> {
        val installed = plugins.associateBy { it.name.lowercase() }
        val releaseCache = ConcurrentHashMap<Pair<GitHubRepositoryCoordinates, String>, LatestReleaseResult>()
        val releaseLock = Mutex()

        val (held, candidates) = manifest.entries.values.partition { it.pluginId.lowercase() in heldBack }
        val initial = held.map { entry ->
            PluginUpdateResult.Skipped(
                entry.pluginId, SkipReason.HELD_BACK,
                "listed in auto-update-ignored-plugins or installed in more than one jar; left alone"
            ).also(onResult)
        }

        val relevant = candidates.filter { entry ->
            val plugin = installed[entry.pluginId.lowercase()]
            plugin != null || (entry.platform != null && entry.platform == serverPlatform)
        }
        dropStaleExcept(relevant.map { it.pluginId })

        return initial + supervisorScope {
            relevant.map { entry ->
                async(Dispatchers.IO) {
                    concurrency.withPermit {
                        guardedSingle(entry.pluginId, entry.repository, onResult) {
                            updateToManifestEntry(entry, installed[entry.pluginId.lowercase()]) { repository, tag ->
                                releaseLock.withLock {
                                    releaseCache.getOrPut(repository to tag) { fetchReleaseByTag(repository, tag) }
                                }
                            }
                        }
                    }
                }
            }.awaitAll()
        }
    }

    private suspend fun updateToManifestEntry(
        entry: ManifestEntry,
        plugin: UpdatablePlugin?,
        fetch: suspend (GitHubRepositoryCoordinates, String) -> LatestReleaseResult
    ): PluginUpdateResult {
        if (plugin != null) {
            val current = Version.parse(plugin.currentVersion)
            if (current != null && current == entry.version) {
                dropStale(entry.pluginId, null)
                return PluginUpdateResult.UpToDate(entry.pluginId, current.normalized)
            }
        }
        dropStale(entry.pluginId, entry.version)

        val target = PluginRepositoryMappings.resolve(entry.pluginId, plugin?.sourceUrl)
        val repository = entry.repository ?: target?.repository
            ?: return PluginUpdateResult.Skipped(
                entry.pluginId, SkipReason.NO_REPOSITORY, "no repository known; set 'repository' in the manifest"
            )

        var lastResult: LatestReleaseResult? = null
        for (tag in entry.candidateTags) {
            val result = fetch(repository, tag)
            lastResult = result
            if (result is LatestReleaseResult.Found) {
                return stage(
                    pluginId = entry.pluginId,
                    installed = plugin,
                    version = entry.version,
                    release = result.value,
                    assetPrefix = target?.assetPrefix ?: entry.pluginId,
                    explicitAsset = entry.asset,
                    request = StagingRequest(
                        pluginId = entry.pluginId,
                        version = entry.version,
                        replaces = plugin?.jarPath,
                        expectedPlatform = plugin?.platform ?: entry.platform,
                        expectedApiVersion = null,
                        expectedSha256 = entry.sha256
                    )
                )
            }
            if (result !is LatestReleaseResult.NotFound) {
                break
            }
        }

        return releaseFailure(entry.pluginId, checkNotNull(lastResult))
    }

    // --- shared ---------------------------------------------------------------------------------

    private suspend fun stage(
        pluginId: String,
        installed: UpdatablePlugin?,
        version: Version,
        release: GitHubRelease,
        assetPrefix: String,
        explicitAsset: String?,
        request: StagingRequest
    ): PluginUpdateResult {
        val alreadyStaged = staging.staged(pluginId)
        if (alreadyStaged != null && Version.parse(alreadyStaged.version) == version) {
            return PluginUpdateResult.Skipped(
                pluginId, SkipReason.ALREADY_STAGED, "$version is staged and installed on the next start"
            )
        }

        val asset = when (val selection = PluginAssetSelector.select(release.assets, assetPrefix, release.tagName, explicitAsset)) {
            is AssetSelectionResult.Selected -> selection.asset
            is AssetSelectionResult.Missing -> return PluginUpdateResult.Skipped(
                pluginId, SkipReason.NO_MATCHING_ASSET,
                "no matching asset in ${release.tagName}; expected ${selection.expectedNames.joinToString()}"
            )

            is AssetSelectionResult.Ambiguous -> return PluginUpdateResult.Failed(
                pluginId = pluginId,
                repository = null,
                operation = "select asset",
                message = "ambiguous assets: ${selection.candidateNames.joinToString()}"
            )
        }

        val staged = staging.stage(request, asset, downloadAsset)
        return PluginUpdateResult.Staged(
            pluginId = pluginId,
            previousVersion = installed?.currentVersion,
            stagedVersion = staged.version,
            jarName = staged.jarName
        )
    }

    /** A staged jar for any other version than [keep] must not be installed on the next start. */
    private fun dropStale(pluginId: String, keep: Version?) {
        if (staging.discardUnless(pluginId, keep)) {
            onStaleDropped(pluginId)
        }
    }

    /**
     * Staged updates of plugins this check does not consider must not be installed either: ignored,
     * no longer installed, not (or no longer) listed in the manifest, no repository. Plugins whose
     * check fails later keep their staged update (a GitHub outage does not throw downloads away).
     */
    private fun dropStaleExcept(pluginIds: List<String>) {
        staging.discardAllExcept(pluginIds.toSet()).forEach(onStaleDropped)
    }

    private fun releaseFailure(pluginId: String, result: LatestReleaseResult): PluginUpdateResult = when (result) {
        is LatestReleaseResult.Found -> error("not a failure")
        is LatestReleaseResult.NotFound -> PluginUpdateResult.Skipped(
            pluginId, SkipReason.NO_PUBLISHED_RELEASE,
            "${result.repository}: ${result.what} not found (or the repository is not visible)"
        )

        is LatestReleaseResult.Failed -> PluginUpdateResult.Failed(
            pluginId = pluginId,
            repository = result.repository,
            operation = result.operation,
            status = result.status,
            message = result.message,
            rateLimit = result.rateLimit
        )
    }

    private suspend fun guarded(
        pluginIds: List<String>,
        repository: GitHubRepositoryCoordinates?,
        onResult: (PluginUpdateResult) -> Unit,
        block: suspend () -> List<PluginUpdateResult>
    ): List<PluginUpdateResult> = try {
        block()
    } catch (exception: CancellationException) {
        throw exception
    } catch (exception: Exception) {
        pluginIds.map { failure(it, repository, exception).also(onResult) }
    }

    private suspend fun guardedSingle(
        pluginId: String,
        repository: GitHubRepositoryCoordinates?,
        onResult: (PluginUpdateResult) -> Unit,
        block: suspend () -> PluginUpdateResult
    ): PluginUpdateResult {
        currentCoroutineContext().ensureActive()
        val result = try {
            block()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            failure(pluginId, repository, exception)
        }
        onResult(result)
        return result
    }

    private fun failure(
        pluginId: String,
        repository: GitHubRepositoryCoordinates?,
        exception: Exception
    ): PluginUpdateResult.Failed {
        val downloadFailure = generateSequence<Throwable>(exception) { it.cause }
            .filterIsInstance<GitHubAssetDownloadException>()
            .firstOrNull()
        val installationFailure = exception as? PluginInstallationException

        return PluginUpdateResult.Failed(
            pluginId = pluginId,
            repository = repository,
            operation = installationFailure?.operation ?: "update",
            status = downloadFailure?.status,
            message = exception.message ?: exception::class.simpleName.orEmpty(),
            rateLimit = downloadFailure?.rateLimit,
            assetName = downloadFailure?.assetName,
            cause = exception
        )
    }

    companion object {
        const val DEFAULT_MAX_CONCURRENCY = 4
    }
}
