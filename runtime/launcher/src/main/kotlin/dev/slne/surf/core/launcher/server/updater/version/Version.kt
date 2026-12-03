package dev.slne.surf.core.launcher.server.updater.version

import java.math.BigInteger

/**
 * A small immutable version value used by both plugin and launcher checks.
 *
 * - The numeric core may have any number of components; missing trailing components compare as
 *   zero, so `1.2` equals `1.2.0` (also for [equals] and [hashCode]).
 * - Pre-release identifiers follow SemVer 2.0.0 (numeric identifiers compare numerically and are
 *   lower than text identifiers, a shorter list is lower). The first text identifier is ranked as a
 *   release stage: `snapshot` < `alpha` < `beta` < `rc`, any other text ranks below `snapshot`.
 *   A stage with a glued number (`rc1`, `beta2`) is read as `rc.1`, `beta.2`.
 * - `<minecraft>-<version>` (for example `1.21.11-2.77.0`, the scheme of surf-api's `version/1.21.11`
 *   branch) is a *line-qualified* version: [line] is `1.21.11`, the rest is the plugin version. It
 *   is not a pre-release of `1.21.11`. Versions of different lines are not comparable for updates,
 *   see [isSameLine].
 */
class Version private constructor(
    /** The Minecraft line of a `<minecraft>-<version>` value, `null` for a plain version. */
    val line: String?,
    private val core: List<BigInteger>,
    private val prerelease: List<PrereleaseIdentifier>,
    val normalized: String
) : Comparable<Version> {
    val isPrerelease: Boolean
        get() = prerelease.isNotEmpty()

    /** The first core component, `0` when missing. */
    val major: BigInteger
        get() = core.firstOrNull() ?: BigInteger.ZERO

    /** Whether both versions belong to the same Minecraft line (both plain, or the same line). */
    fun isSameLine(other: Version): Boolean = line == other.line

    override fun compareTo(other: Version): Int {
        if (line != other.line) {
            // Total order for sorting only; updates never cross lines (see isSameLine).
            return when {
                line == null -> -1
                other.line == null -> 1
                else -> compareCore(lineCore(line), lineCore(other.line))
                    .takeIf { it != 0 } ?: line.compareTo(other.line)
            }
        }

        val coreComparison = compareCore(core, other.core)
        if (coreComparison != 0) {
            return coreComparison
        }

        if (prerelease.isEmpty() || other.prerelease.isEmpty()) {
            return when {
                prerelease.isEmpty() && other.prerelease.isEmpty() -> 0
                prerelease.isEmpty() -> 1
                else -> -1
            }
        }

        val prereleaseLength = minOf(prerelease.size, other.prerelease.size)
        repeat(prereleaseLength) { index ->
            val comparison = prerelease[index].compareTo(other.prerelease[index], index == 0)
            if (comparison != 0) {
                return comparison
            }
        }

        return prerelease.size.compareTo(other.prerelease.size)
    }

    override fun equals(other: Any?): Boolean = other is Version && compareTo(other) == 0

    override fun hashCode(): Int {
        val trimmedCore = core.dropLastWhile { it == BigInteger.ZERO }
        return listOf(line, trimmedCore, prerelease).hashCode()
    }

    override fun toString() = normalized

    companion object {
        private val versionPattern = Regex(
            """^[vV]?([0-9]+(?:\.[0-9]+)*)(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?(?:\+([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?$"""
        )

        /** `2.77.0` or `2.77.0-SNAPSHOT` after a Minecraft core: a line-qualified version. */
        private val lineQualifiedPattern = Regex("""^([0-9]+(?:\.[0-9]+)+)(?:-(.+))?$""")
        private val gluedStagePattern = Regex("""^([A-Za-z]+)([0-9]+)$""")

        fun parse(value: String): Version? {
            val match = versionPattern.matchEntire(value.trim()) ?: return null
            val coreText = match.groupValues[1]
            val prereleaseText = match.groupValues[2]

            val lineQualified = lineQualifiedPattern.matchEntire(prereleaseText)
            if (lineQualified != null) {
                val innerCore = lineQualified.groupValues[1]
                val innerPrerelease = lineQualified.groupValues[2]
                return Version(
                    line = coreText,
                    core = parseCore(innerCore),
                    prerelease = parsePrerelease(innerPrerelease),
                    normalized = buildString {
                        append(coreText).append('-').append(innerCore)
                        if (innerPrerelease.isNotEmpty()) append('-').append(innerPrerelease)
                    }
                )
            }

            return Version(
                line = null,
                core = parseCore(coreText),
                prerelease = parsePrerelease(prereleaseText),
                normalized = buildString {
                    append(coreText)
                    if (prereleaseText.isNotEmpty()) append('-').append(prereleaseText)
                }
            )
        }

        private fun parseCore(text: String) = text.split('.').map { it.toBigInteger() }

        private fun parsePrerelease(text: String): List<PrereleaseIdentifier> = text
            .takeIf(String::isNotEmpty)
            ?.split('.')
            ?.flatMap { identifier ->
                val glued = gluedStagePattern.matchEntire(identifier)
                if (glued != null) {
                    listOf(
                        PrereleaseIdentifier.Text(glued.groupValues[1].lowercase()),
                        PrereleaseIdentifier.Numeric(glued.groupValues[2].toBigInteger())
                    )
                } else {
                    listOf(
                        identifier.toBigIntegerOrNull()
                            ?.let(PrereleaseIdentifier::Numeric)
                            ?: PrereleaseIdentifier.Text(identifier.lowercase())
                    )
                }
            }
            .orEmpty()

        private fun lineCore(line: String) = parseCore(line)

        private fun compareCore(left: List<BigInteger>, right: List<BigInteger>): Int {
            val length = maxOf(left.size, right.size)
            repeat(length) { index ->
                val comparison = left.getOrElse(index) { BigInteger.ZERO }
                    .compareTo(right.getOrElse(index) { BigInteger.ZERO })
                if (comparison != 0) {
                    return comparison
                }
            }
            return 0
        }
    }
}

private sealed interface PrereleaseIdentifier {
    fun compareTo(other: PrereleaseIdentifier, stageIdentifier: Boolean): Int

    data class Numeric(val value: BigInteger) : PrereleaseIdentifier {
        override fun compareTo(other: PrereleaseIdentifier, stageIdentifier: Boolean) = when (other) {
            is Numeric -> value.compareTo(other.value)
            is Text -> -1
        }
    }

    data class Text(val value: String) : PrereleaseIdentifier {
        override fun compareTo(other: PrereleaseIdentifier, stageIdentifier: Boolean) = when (other) {
            is Numeric -> 1
            is Text -> if (stageIdentifier) {
                val rankComparison = stageRank(value).compareTo(stageRank(other.value))
                rankComparison.takeIf { it != 0 } ?: value.compareTo(other.value)
            } else {
                value.compareTo(other.value)
            }
        }

        private fun stageRank(value: String) = when (value) {
            "snapshot" -> 0
            "alpha" -> 1
            "beta" -> 2
            "rc" -> 3
            else -> -1
        }
    }
}
