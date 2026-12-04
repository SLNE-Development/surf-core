package dev.slne.surf.core.launcher.server.updater.install

import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import dev.slne.surf.core.launcher.server.updater.PluginDescriptors
import dev.slne.surf.core.launcher.server.updater.TestJars
import dev.slne.surf.core.launcher.server.updater.asset.ReleaseAsset
import dev.slne.surf.core.launcher.server.updater.io.moveReplacingAtomically
import dev.slne.surf.core.launcher.server.updater.version.Version
import java.io.IOException
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir

class StagedUpdatesTest {
    @TempDir
    lateinit var root: Path

    private val plugins get() = root.resolve("plugins")
    private val source get() = root.resolve("source")

    private fun asset(name: String, file: Path, sha256: String? = null) =
        ReleaseAsset(1, name, Files.size(file), URI("https://api.github.com/assets/1"), sha256)

    private fun installedOld(): Path = TestJars.paper(plugins.resolve("surf-core-paper-3.0.9-all.jar"), "surf-core-paper", "3.0.9")

    private fun newJar(version: String = "3.0.10", id: String = "surf-core-paper", apiVersion: String = "26.3"): Path =
        TestJars.paper(source.resolve("new-$version.jar"), id, version, apiVersion)

    private fun request(
        replaces: Path?,
        version: String = "3.0.10",
        sha256: String? = null,
        apiVersion: String? = "26.3"
    ) = StagingRequest(
        pluginId = "surf-core-paper",
        version = checkNotNull(Version.parse(version)),
        replaces = replaces,
        expectedPlatform = ServerPlatform.PAPER,
        expectedApiVersion = apiVersion,
        expectedSha256 = sha256
    )

    private fun copyDownload(file: Path): suspend (ReleaseAsset, Path) -> Unit = { _, target ->
        Files.copy(file, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
    }

    private fun jarsIn(directory: Path) = Files.list(directory).use { paths ->
        paths.filter { it.fileName.toString().endsWith(".jar") }.map { it.fileName.toString() }.sorted().toList()
    }

    @Test
    fun `staging leaves the installed jar alone and apply swaps it with a backup`() = runBlocking {
        val old = installedOld()
        val jar = newJar()
        val updates = StagedUpdates(plugins)

        val staged = updates.stage(request(old), asset("surf-core-paper-3.0.10-all.jar", jar), copyDownload(jar))
        assertEquals(listOf("surf-core-paper-3.0.9-all.jar"), jarsIn(plugins))
        assertEquals(staged, updates.staged("surf-core-paper"))

        val applied = updates.applyAll()
        assertEquals(1, applied.size)
        assertEquals(listOf("surf-core-paper-3.0.10-all.jar"), jarsIn(plugins))
        assertEquals("3.0.10", PluginDescriptors.read(plugins.resolve("surf-core-paper-3.0.10-all.jar")).version)
        assertNotNull(applied.single().backupPath)
        assertTrue(Files.isRegularFile(applied.single().backupPath!!))
        assertNull(updates.staged("surf-core-paper"))
        assertTrue(updates.applyAll().isEmpty())
    }

    @Test
    fun `checksum, identity, version and api-version are verified before staging`() = runBlocking {
        val old = installedOld()
        val updates = StagedUpdates(plugins)

        val jar = newJar()
        val wrongSha = "0".repeat(64)
        assertThrows<PluginInstallationException> {
            runBlocking { updates.stage(request(old, sha256 = wrongSha), asset("a.jar", jar), copyDownload(jar)) }
        }
        assertThrows<PluginInstallationException> {
            runBlocking { updates.stage(request(old), asset("a.jar", jar, sha256 = wrongSha), copyDownload(jar)) }
        }

        val otherPlugin = newJar(id = "surf-other-paper")
        assertThrows<PluginInstallationException> {
            runBlocking { updates.stage(request(old), asset("a.jar", otherPlugin), copyDownload(otherPlugin)) }
        }

        val otherVersion = newJar(version = "3.0.11")
        assertThrows<PluginInstallationException> {
            runBlocking { updates.stage(request(old), asset("a.jar", otherVersion), copyDownload(otherVersion)) }
        }

        val otherLine = newJar(apiVersion = "26.2")
        assertThrows<PluginInstallationException> {
            runBlocking { updates.stage(request(old), asset("a.jar", otherLine), copyDownload(otherLine)) }
        }

        val velocityJar = TestJars.velocity(source.resolve("v.jar"), "surf-core-paper", "3.0.10")
        assertThrows<PluginInstallationException> {
            runBlocking { updates.stage(request(old, apiVersion = null), asset("a.jar", velocityJar), copyDownload(velocityJar)) }
        }

        assertThrows<PluginInstallationException> {
            runBlocking { updates.stage(request(old), asset("../evil.jar", jar), copyDownload(jar)) }
        }

        assertNull(updates.staged("surf-core-paper"))
        assertEquals(listOf("surf-core-paper-3.0.9-all.jar"), jarsIn(plugins))
    }

    @Test
    fun `a matching checksum from the manifest is accepted`() = runBlocking {
        val old = installedOld()
        val jar = newJar()
        val sha = StagedUpdates.sha256(jar)
        val updates = StagedUpdates(plugins)
        updates.stage(request(old, sha256 = sha), asset("x.jar", jar), copyDownload(jar))
        assertEquals(sha, updates.staged("surf-core-paper")?.sha256)
    }

    @Test
    fun `a crash after the move and before deleting the old jar converges on replay`() = runBlocking {
        val old = installedOld()
        val jar = newJar()
        StagedUpdates(plugins).stage(request(old), asset("surf-core-paper-3.0.10-all.jar", jar), copyDownload(jar))

        // First start: the move into plugins/ succeeds, then the "process dies" (delete fails).
        var moves = 0
        val crashing = StagedUpdates(plugins, move = { from, to ->
            moveReplacingAtomically(from, to)
            if (to.parent == plugins) {
                moves++
                throw IOException("simulated crash")
            }
        })
        assertTrue(crashing.applyAll().isEmpty())
        assertEquals(1, moves)
        assertEquals(2, jarsIn(plugins).size)

        // Next start replays the journal: exactly one jar per plugin id remains.
        val applied = StagedUpdates(plugins).applyAll()
        assertEquals(1, applied.size)
        assertEquals(listOf("surf-core-paper-3.0.10-all.jar"), jarsIn(plugins))
    }

    @Test
    fun `a crash before the move keeps the old jar and installs on replay`() = runBlocking {
        val old = installedOld()
        val jar = newJar()
        StagedUpdates(plugins).stage(request(old), asset("surf-core-paper-3.0.10-all.jar", jar), copyDownload(jar))

        val failing = StagedUpdates(plugins, move = { _, _ -> throw IOException("disk full") })
        assertTrue(failing.applyAll().isEmpty())
        assertEquals(listOf("surf-core-paper-3.0.9-all.jar"), jarsIn(plugins))

        assertEquals(1, StagedUpdates(plugins).applyAll().size)
        assertEquals(listOf("surf-core-paper-3.0.10-all.jar"), jarsIn(plugins))
    }

    @Test
    fun `a corrupted staged jar is dropped and the installed one stays`() = runBlocking {
        val old = installedOld()
        val jar = newJar()
        val updates = StagedUpdates(plugins)
        updates.stage(request(old), asset("surf-core-paper-3.0.10-all.jar", jar), copyDownload(jar))
        Files.write(plugins.resolve(".staged").resolve("surf-core-paper.jar"), byteArrayOf(1, 2, 3))

        assertTrue(updates.applyAll().isEmpty())
        assertEquals(listOf("surf-core-paper-3.0.9-all.jar"), jarsIn(plugins))
        assertNull(updates.staged("surf-core-paper"))
    }

    @Test
    fun `new plugins are installed and orphaned downloads removed`() = runBlocking {
        Files.createDirectories(plugins)
        Files.writeString(plugins.resolve(".surf-core-paper-123.download"), "x")
        val jar = TestJars.minestom(source.resolve("m.jar"), "surf-core-minestom", "3.0.10")
        val updates = StagedUpdates(plugins)
        updates.stage(
            StagingRequest("surf-core-minestom", checkNotNull(Version.parse("3.0.10")), null, ServerPlatform.MINESTOM, null, null),
            asset("surf-core-minestom-3.0.10-all.jar", jar),
            copyDownload(jar)
        )

        val applied = updates.applyAll()
        assertNull(applied.single().backupPath)
        assertEquals(listOf("surf-core-minestom-3.0.10-all.jar"), jarsIn(plugins))
        assertFalse(Files.exists(plugins.resolve(".surf-core-paper-123.download")))
    }

    @Test
    fun `a new plugin is not staged or installed next to a jar with the same id`() = runBlocking {
        val old = installedOld()
        val jar = newJar()
        val updates = StagedUpdates(plugins)

        // Staging refuses it right away ...
        assertThrows<PluginInstallationException> {
            runBlocking { updates.stage(request(null), asset("surf-core-paper-3.0.10-all.jar", jar), copyDownload(jar)) }
        }
        assertNull(updates.staged("surf-core-paper"))

        // ... and a journal staged before the jar appeared is not installed next to it.
        Files.delete(old)
        updates.stage(request(null), asset("surf-core-paper-3.0.10-all.jar", jar), copyDownload(jar))
        installedOld()
        assertTrue(updates.applyAll().isEmpty())
        assertEquals(listOf("surf-core-paper-3.0.9-all.jar"), jarsIn(plugins))
        assertNull(updates.staged("surf-core-paper"))
    }

    @Test
    fun `an update staged under another configuration or for an ignored plugin is not installed`() = runBlocking {
        val old = installedOld()
        val jar = newJar()
        val asset = asset("surf-core-paper-3.0.10-all.jar", jar)

        StagedUpdates(plugins, policy = "latest").stage(request(old), asset, copyDownload(jar))
        assertTrue(StagedUpdates(plugins, policy = "manifest:network.yml").applyAll().isEmpty())
        assertEquals(listOf("surf-core-paper-3.0.9-all.jar"), jarsIn(plugins))
        assertNull(StagedUpdates(plugins).staged("surf-core-paper"))

        StagedUpdates(plugins, policy = "latest").stage(request(old), asset, copyDownload(jar))
        val ignoring = StagedUpdates(plugins, policy = "latest", ignoredPluginIds = setOf("SURF-CORE-PAPER"))
        assertTrue(ignoring.applyAll().isEmpty())
        assertEquals(listOf("surf-core-paper-3.0.9-all.jar"), jarsIn(plugins))
        assertNull(ignoring.staged("surf-core-paper"))
    }

    @Test
    fun `discardAllExcept keeps only the given plugin ids`() = runBlocking {
        val old = installedOld()
        val jar = newJar()
        val updates = StagedUpdates(plugins)
        updates.stage(request(old), asset("surf-core-paper-3.0.10-all.jar", jar), copyDownload(jar))

        assertEquals(emptyList<String>(), updates.discardAllExcept(setOf("Surf-Core-Paper")))
        assertNotNull(updates.staged("surf-core-paper"))
        assertEquals(listOf("surf-core-paper"), updates.discardAllExcept(emptySet()))
        assertNull(updates.staged("surf-core-paper"))
        assertFalse(Files.exists(plugins.resolve(".staged").resolve("surf-core-paper.jar")))
    }

    @Test
    fun `backups are pruned to the retention`() = runBlocking {
        var old = installedOld()
        val updates = StagedUpdates(plugins, backupRetention = 1)
        for (version in listOf("3.0.10", "3.0.11", "3.0.12")) {
            val jar = newJar(version)
            updates.stage(request(old, version = version), asset("surf-core-paper-$version-all.jar", jar), copyDownload(jar))
            old = updates.applyAll().single().installedPath
            Thread.sleep(5)
        }
        assertEquals(1, Files.list(plugins.resolve(".old")).use { it.count() })
    }
}
