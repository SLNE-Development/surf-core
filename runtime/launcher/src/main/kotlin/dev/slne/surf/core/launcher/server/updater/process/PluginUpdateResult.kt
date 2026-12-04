package dev.slne.surf.core.launcher.server.updater.process

import dev.slne.surf.core.launcher.server.updater.GitHubRepositoryCoordinates

sealed interface PluginUpdateResult {
    val pluginId: String

    data class UpToDate(
        override val pluginId: String,
        val version: String
    ) : PluginUpdateResult

    /** Downloaded, verified and staged; installed on the next start. */
    data class Staged(
        override val pluginId: String,
        val previousVersion: String?,
        val stagedVersion: String,
        val jarName: String
    ) : PluginUpdateResult

    data class Skipped(
        override val pluginId: String,
        val reason: SkipReason,
        val message: String
    ) : PluginUpdateResult

    data class Failed(
        override val pluginId: String,
        val repository: GitHubRepositoryCoordinates?,
        val operation: String,
        val message: String,
        val status: Int? = null,
        val rateLimit: String? = null,
        val assetName: String? = null,
        val cause: Throwable? = null
    ) : PluginUpdateResult
}

enum class SkipReason {
    ALREADY_STAGED,
    MALFORMED_CURRENT_VERSION,
    MALFORMED_RELEASE_VERSION,
    NO_PUBLISHED_RELEASE,
    NO_MATCHING_ASSET,
    NO_REPOSITORY,
    OTHER_MINECRAFT_LINE,
    MAJOR_UPDATE,
    NOT_IN_MANIFEST,
    /** Ignored by `auto-update-ignored-plugins` or installed in more than one jar. */
    HELD_BACK
}

data class PluginUpdateSummary(
    val checkedPluginCount: Int,
    val stagedCount: Int,
    val upToDateCount: Int,
    val skippedCount: Int,
    val failedCount: Int,
    val durationMs: Long
) {
    companion object {
        fun from(
            checkedPluginCount: Int,
            results: Collection<PluginUpdateResult>,
            durationMs: Long
        ) = PluginUpdateSummary(
            checkedPluginCount = checkedPluginCount,
            stagedCount = results.count { it is PluginUpdateResult.Staged },
            upToDateCount = results.count { it is PluginUpdateResult.UpToDate },
            skippedCount = results.count { it is PluginUpdateResult.Skipped },
            failedCount = results.count { it is PluginUpdateResult.Failed },
            durationMs = durationMs.coerceAtLeast(0)
        )
    }
}
