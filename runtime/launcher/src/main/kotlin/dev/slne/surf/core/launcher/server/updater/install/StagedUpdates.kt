package dev.slne.surf.core.launcher.server.updater.install

import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import dev.slne.surf.core.launcher.server.updater.PluginDescriptors
import dev.slne.surf.core.launcher.server.updater.asset.ReleaseAsset
import dev.slne.surf.core.launcher.server.updater.io.moveReplacingAtomically
import dev.slne.surf.core.launcher.server.updater.version.Version
import java.io.Serial
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class PluginInstallationException(
    val operation: String,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause) {
    companion object {
        @Serial
        private const val serialVersionUID: Long = -6356641373606594763L
    }
}

/** What a downloaded jar must be before it is staged. */
data class StagingRequest(
    val pluginId: String,
    val version: Version,
    /** The jar it replaces, `null` for a new plugin. */
    val replaces: Path?,
    val expectedPlatform: ServerPlatform?,
    /** Paper `api-version` the new jar must carry (the installed jar's), `null` to not check. */
    val expectedApiVersion: String?,
    /** SHA-256 from the manifest; wins over the asset's digest. */
    val expectedSha256: String?
)

/** The journal entry of one staged update: `plugins/.staged/<id>.update.json`. */
data class StagedUpdate(
    val pluginId: String,
    val version: String,
    val sha256: String,
    /** File name the jar gets in `plugins/`. */
    val jarName: String,
    /** File name of the jar it replaces in `plugins/`, `null` for a new plugin. */
    val replaces: String?,
    /** File name of the staged jar in `plugins/.staged/`. */
    val stagedFile: String,
    /** The update policy it was staged under ([StagedUpdates.policy]); `null` for unknown. */
    val policy: String? = null
)

data class AppliedUpdate(val pluginId: String, val version: String, val installedPath: Path, val backupPath: Path?)

/**
 * Updates are downloaded and verified while the server runs ([stage]) and installed on the next
 * start, before the server process exists ([applyAll]); the start itself needs no network.
 *
 * Staging: download to `.staged/<id>.download`, `fsync`, verify (size, SHA-256, jar, descriptor id,
 * version, platform, `api-version`), rename to `.staged/<id>.jar`, then write the journal entry
 * `.staged/<id>.update.json` (temporary file + atomic rename; the entry is the commit marker).
 *
 * Applying replays each journal entry; every step is idempotent, so a crash at any point followed
 * by another start leaves exactly one jar per plugin id. An entry that is not yet applied is dropped
 * instead when its plugin is in [ignoredPluginIds] or it was staged under another [policy] (the
 * update configuration changed since, e.g. a manifest was configured):
 * 1. staged jar present: check its SHA-256, copy the old jar to `.old/`, move the staged jar to
 *    `plugins/<jarName>` (atomic, replacing);
 *    a new plugin (no jar it replaces) is not installed when a jar with its id exists;
 * 2. old jar under a different name still present: delete it;
 * 3. delete the journal entry.
 */
class StagedUpdates(
    private val pluginsPath: Path,
    private val stagingPath: Path = pluginsPath.resolve(".staged"),
    private val backupPath: Path = pluginsPath.resolve(".old"),
    private val backupRetention: Int = 1,
    private val clock: Clock = Clock.systemUTC(),
    private val move: (Path, Path) -> Unit = ::moveReplacingAtomically,
    private val log: (String) -> Unit = {},
    /**
     * Identifies the update configuration (latest releases or which manifest); stored with each
     * staged update, which is only installed under the same policy.
     */
    private val policy: String = "",
    /** Plugin ids (any case) whose staged updates are dropped instead of installed. */
    ignoredPluginIds: Set<String> = emptySet()
) {
    private val ignoredPluginIds = ignoredPluginIds.map { it.lowercase() }.toSet()

    private val mapper: ObjectMapper = jacksonObjectMapper()

    init {
        require(backupRetention >= 0) { "Backup retention must not be negative" }
    }

    /** The staged update of [pluginId], if a valid journal entry exists. */
    fun staged(pluginId: String): StagedUpdate? {
        val journal = journalPath(pluginId)
        if (!Files.isRegularFile(journal)) {
            return null
        }
        return runCatching { mapper.readValue<StagedUpdate>(journal.toFile()) }.getOrNull()
    }

    /**
     * Drops the staged update of [pluginId] unless it is [keep]: the update decision changed (pin
     * moved, rollback, release withdrawn), so the next start must not install it. Returns whether
     * something was dropped.
     */
    fun discardUnless(pluginId: String, keep: Version?): Boolean {
        val entry = staged(pluginId)
        val journal = journalPath(pluginId)
        if (entry == null) {
            if (Files.exists(journal)) {
                Files.deleteIfExists(journal)
                return true
            }
            return false
        }
        if (keep != null && Version.parse(entry.version) == keep) {
            return false
        }
        discard(entry, journal)
        return true
    }

    /**
     * Drops the staged update of every plugin id not in [keep] (any case): the last check no longer
     * considers it (ignored, no longer listed in the manifest, no longer installed, or the manifest
     * could not be loaded). Returns the dropped plugin ids.
     */
    fun discardAllExcept(keep: Set<String>): List<String> {
        if (!Files.isDirectory(stagingPath)) return emptyList()
        val kept = keep.map { it.lowercase() }.toSet()
        return journals().mapNotNull { journal ->
            val entry = runCatching { mapper.readValue<StagedUpdate>(journal.toFile()) }.getOrNull()
            when {
                entry == null -> {
                    Files.deleteIfExists(journal)
                    journal.fileName.toString().removeSuffix(JOURNAL_SUFFIX)
                }

                entry.pluginId.lowercase() in kept -> null
                else -> {
                    discard(entry, journal)
                    entry.pluginId
                }
            }
        }
    }

    suspend fun stage(
        request: StagingRequest,
        asset: ReleaseAsset,
        download: suspend (ReleaseAsset, Path) -> Unit
    ): StagedUpdate {
        val jarName = validateAssetName(asset.name)
        val safeId = safeName(request.pluginId)
        val temporary = stagingPath.resolve("$safeId.download")

        withContext(Dispatchers.IO) {
            Files.createDirectories(stagingPath)
            Files.deleteIfExists(temporary)
        }

        try {
            try {
                download(asset, temporary)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                throw PluginInstallationException(
                    "download",
                    "download failed for ${asset.name}: ${exception.message ?: exception::class.simpleName}",
                    exception
                )
            }

            return withContext(Dispatchers.IO) {
                val sha256 = verify(temporary, asset, request)
                checkTargetName(jarName, request.replaces)
                if (request.replaces == null) {
                    otherJarWithId(request.pluginId)?.let { existing ->
                        throw PluginInstallationException(
                            "install", "${request.pluginId} is already installed as ${existing.fileName}"
                        )
                    }
                }

                val stagedFile = "$safeId.jar"
                move(temporary, stagingPath.resolve(stagedFile))

                val entry = StagedUpdate(
                    pluginId = request.pluginId,
                    version = request.version.normalized,
                    sha256 = sha256,
                    jarName = jarName,
                    replaces = request.replaces?.fileName?.toString(),
                    stagedFile = stagedFile,
                    policy = policy
                )
                writeJournal(entry)
                entry
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                Files.deleteIfExists(temporary)
            }
        }
    }

    /** Installs every staged update; called on the start path. Never throws for a single entry. */
    fun applyAll(): List<AppliedUpdate> {
        cleanupOrphans()
        if (!Files.isDirectory(stagingPath)) {
            return emptyList()
        }

        return journals().mapNotNull { journal ->
            try {
                apply(journal)
            } catch (exception: Exception) {
                log("Could not install staged update $journal: ${exception.message ?: exception::class.simpleName}")
                null
            }
        }
    }

    private fun apply(journal: Path): AppliedUpdate? {
        val entry = try {
            mapper.readValue<StagedUpdate>(journal.toFile())
        } catch (exception: Exception) {
            log("Dropping unreadable staged update $journal")
            Files.deleteIfExists(journal)
            return null
        }

        val staged = stagingPath.resolve(validateAssetName(entry.stagedFile))
        val target = pluginsPath.resolve(validateAssetName(entry.jarName))
        val old = entry.replaces?.let { pluginsPath.resolve(validateAssetName(it)) }
        var backup: Path? = null

        if (Files.isRegularFile(staged)) {
            // Not applied yet (a half-applied entry is always finished, see the class doc).
            if (entry.pluginId.lowercase() in ignoredPluginIds) {
                log("Not installing ${entry.pluginId} ${entry.version}: it is in auto-update-ignored-plugins")
                discard(entry, journal)
                return null
            }
            if (entry.policy != policy) {
                log("Not installing ${entry.pluginId} ${entry.version}: staged under another update configuration")
                discard(entry, journal)
                return null
            }
            if (sha256(staged) != entry.sha256) {
                log("Staged jar of ${entry.pluginId} does not match its checksum; dropping it")
                discard(entry, journal)
                return null
            }
            if (target != old && Files.exists(target)) {
                log("Not installing ${entry.pluginId} ${entry.version}: $target already exists")
                discard(entry, journal)
                return null
            }
            if (old == null) {
                otherJarWithId(entry.pluginId)?.let { existing ->
                    log("Not installing ${entry.pluginId} ${entry.version}: already installed as ${existing.fileName}")
                    discard(entry, journal)
                    return null
                }
            } else if (!Files.isRegularFile(old) && otherJarWithId(entry.pluginId) != null) {
                log("Not installing ${entry.pluginId} ${entry.version}: the installed jar changed since staging")
                discard(entry, journal)
                return null
            }

            if (old != null && Files.isRegularFile(old) && backupRetention > 0) {
                backup = backup(entry.pluginId, old)
            }
            move(staged, target)
            syncDirectory(pluginsPath)
        } else if (!Files.isRegularFile(target)) {
            log("Staged jar of ${entry.pluginId} is missing; dropping the entry")
            Files.deleteIfExists(journal)
            return null
        }

        if (old != null && old != target) {
            Files.deleteIfExists(old)
        }
        Files.deleteIfExists(journal)
        syncDirectory(stagingPath)

        runCatching { pruneBackups(entry.pluginId) }
            .onFailure { log("Could not prune old backups of ${entry.pluginId}: ${it.message}") }

        return AppliedUpdate(entry.pluginId, entry.version, target, backup)
    }

    /** Leftovers of interrupted downloads (also of the former installer: `plugins/.*.download`). */
    fun cleanupOrphans() {
        listOf(pluginsPath, stagingPath).filter(Files::isDirectory).forEach { directory ->
            Files.list(directory).use { paths ->
                paths.filter { it.fileName.toString().endsWith(".download") }.toList()
            }.forEach { orphan ->
                try {
                    Files.deleteIfExists(orphan)
                } catch (exception: Exception) {
                    log("Could not delete $orphan: ${exception.message}")
                }
            }
        }
    }

    private fun discard(entry: StagedUpdate, journal: Path) {
        Files.deleteIfExists(stagingPath.resolve(entry.stagedFile))
        Files.deleteIfExists(journal)
    }

    private fun verify(path: Path, asset: ReleaseAsset, request: StagingRequest): String {
        fun invalid(message: String, cause: Throwable? = null): Nothing =
            throw PluginInstallationException("validation", message, cause)

        if (!Files.isRegularFile(path)) invalid("downloaded file does not exist")
        val actualSize = Files.size(path)
        if (actualSize <= 0) invalid("downloaded file is empty")
        if (asset.size != null && actualSize != asset.size) {
            invalid("downloaded size $actualSize does not match expected size ${asset.size}")
        }

        val sha256 = sha256(path)
        val expected = request.expectedSha256 ?: asset.sha256
        if (expected != null && !expected.equals(sha256, ignoreCase = true)) {
            invalid("SHA-256 $sha256 does not match the expected $expected")
        }

        val descriptor = try {
            PluginDescriptors.read(path)
        } catch (exception: Exception) {
            invalid("downloaded file is not a readable plugin jar: ${exception.message}", exception)
        }
        if (!descriptor.id.equals(request.pluginId, ignoreCase = true)) {
            invalid("jar is plugin '${descriptor.id}', expected '${request.pluginId}'")
        }
        val jarVersion = Version.parse(descriptor.version)
        if (jarVersion == null || jarVersion != request.version) {
            invalid("jar has version '${descriptor.version}', expected '${request.version}'")
        }
        if (request.expectedPlatform != null && descriptor.platform != request.expectedPlatform) {
            invalid("jar is for ${descriptor.platform?.id ?: "an unknown platform"}, expected ${request.expectedPlatform.id}")
        }
        if (request.expectedApiVersion != null && descriptor.apiVersion != request.expectedApiVersion) {
            invalid("jar has api-version '${descriptor.apiVersion}', the installed one '${request.expectedApiVersion}'")
        }
        return sha256
    }

    private fun checkTargetName(jarName: String, replaces: Path?) {
        val target = pluginsPath.resolve(jarName).toAbsolutePath().normalize()
        val old = replaces?.toAbsolutePath()?.normalize()
        if (target != old && Files.exists(target)) {
            throw PluginInstallationException("install", "refusing to overwrite existing file $target")
        }
    }

    private fun writeJournal(entry: StagedUpdate) {
        val journal = journalPath(entry.pluginId)
        val temporary = stagingPath.resolve("${safeName(entry.pluginId)}.update.tmp")
        FileChannel.open(
            temporary,
            StandardOpenOption.CREATE,
            StandardOpenOption.WRITE,
            StandardOpenOption.TRUNCATE_EXISTING
        ).use { channel ->
            channel.write(java.nio.ByteBuffer.wrap(mapper.writeValueAsBytes(entry)))
            channel.force(true)
        }
        move(temporary, journal)
        syncDirectory(stagingPath)
    }

    private fun backup(pluginId: String, old: Path): Path {
        Files.createDirectories(backupPath)
        val timestamp = BACKUP_TIMESTAMP_FORMATTER.format(Instant.now(clock))
        val backup = backupPath.resolve("${backupPrefix(pluginId)}$timestamp-${old.fileName}")
        Files.copy(old, backup, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
        return backup
    }

    private fun pruneBackups(pluginId: String) {
        if (!Files.isDirectory(backupPath)) return
        val prefix = backupPrefix(pluginId)
        val backups = Files.list(backupPath).use { paths ->
            paths.filter { Files.isRegularFile(it) && it.fileName.toString().startsWith(prefix) }
                .sorted(compareByDescending<Path> { it.fileName.toString() })
                .toList()
        }
        backups.drop(backupRetention).forEach(Files::deleteIfExists)
    }

    private fun otherJarWithId(pluginId: String): Path? {
        if (!Files.isDirectory(pluginsPath)) return null
        val jars = Files.list(pluginsPath).use { paths ->
            paths.filter { Files.isRegularFile(it) && it.fileName.toString().endsWith(".jar", ignoreCase = true) }.toList()
        }
        return jars.firstOrNull { jar ->
            runCatching { PluginDescriptors.read(jar).id.equals(pluginId, ignoreCase = true) }.getOrDefault(false)
        }
    }

    private fun journals(): List<Path> = Files.list(stagingPath).use { paths ->
        paths.filter { it.fileName.toString().endsWith(JOURNAL_SUFFIX) }.sorted().toList()
    }

    private fun journalPath(pluginId: String) = stagingPath.resolve("${safeName(pluginId)}$JOURNAL_SUFFIX")

    private fun backupPrefix(pluginId: String) = "${safeName(pluginId)}--"

    companion object {
        private const val JOURNAL_SUFFIX = ".update.json"
        private val BACKUP_TIMESTAMP_FORMATTER = DateTimeFormatter
            .ofPattern("yyyyMMdd-HHmmss-SSS")
            .withZone(ZoneOffset.UTC)

        fun safeName(value: String) = value.replace(Regex("[^A-Za-z0-9._-]"), "_")

        fun sha256(path: Path): String {
            val digest = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(path).use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        /** Rejects names that are empty, contain a path separator or are `.`/`..`. */
        fun validateAssetName(name: String): String {
            if (name.isBlank() || '/' in name || '\\' in name || name == "." || name == ".." || '\u0000' in name) {
                throw PluginInstallationException("validation", "invalid file name '$name'")
            }
            return name
        }

        /** Makes renames in [directory] durable; not supported (and not needed) on Windows. */
        private fun syncDirectory(directory: Path) {
            try {
                FileChannel.open(directory, StandardOpenOption.READ).use { it.force(true) }
            } catch (_: Exception) {
                // Directories cannot be opened as channels on Windows.
            }
        }
    }
}
