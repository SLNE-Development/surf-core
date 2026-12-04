package dev.slne.surf.core.launcher.server.updater.process

import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import dev.slne.surf.core.launcher.server.updater.GitHubRepositoryCoordinates
import dev.slne.surf.core.launcher.server.updater.PluginDescriptors
import dev.slne.surf.core.launcher.server.updater.TestJars
import dev.slne.surf.core.launcher.server.updater.UpdatablePlugin
import dev.slne.surf.core.launcher.server.updater.asset.ReleaseAsset
import dev.slne.surf.core.launcher.server.updater.github.GitHubRelease
import dev.slne.surf.core.launcher.server.updater.github.LatestReleaseResult
import dev.slne.surf.core.launcher.server.updater.install.StagedUpdates
import dev.slne.surf.core.launcher.server.updater.manifest.UpdateManifest
import dev.slne.surf.core.launcher.server.updater.version.Version
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class PluginUpdateServiceTest {
    @TempDir
    lateinit var root: Path

    private val plugins get() = root.resolve("plugins")
    private val source get() = root.resolve("release")
    private val core = GitHubRepositoryCoordinates("SLNE-Development", "surf-core")

    private val releases = mutableMapOf<String, GitHubRelease>()
    private val files = mutableMapOf<Long, Path>()
    private val fetchedLatest = mutableListOf<GitHubRepositoryCoordinates>()
    private val fetchedTags = mutableListOf<String>()

    private fun publish(tag: String, vararg jars: Pair<String, Path>) {
        val assets = jars.mapIndexed { index, (name, file) ->
            val id = (releases.size * 100 + index).toLong()
            files[id] = file
            ReleaseAsset(id, name, Files.size(file), URI("https://api.github.com/assets/$id"), StagedUpdates.sha256(file))
        }
        releases[tag] = GitHubRelease(tag, null, assets)
    }

    private fun service(platform: ServerPlatform? = ServerPlatform.PAPER, latestTag: String? = null) = PluginUpdateService(
        staging = StagedUpdates(plugins),
        fetchLatestRelease = { repository ->
            fetchedLatest += repository
            latestTag?.let { releases[it] }?.let(LatestReleaseResult::Found)
                ?: LatestReleaseResult.NotFound(repository, "latest release")
        },
        fetchReleaseByTag = { repository, tag ->
            fetchedTags += tag
            releases[tag]?.let(LatestReleaseResult::Found) ?: LatestReleaseResult.NotFound(repository, "release $tag")
        },
        downloadAsset = { asset, target -> Files.copy(files.getValue(asset.id), target, StandardCopyOption.REPLACE_EXISTING) },
        serverPlatform = platform
    )

    private fun installed(id: String, version: String, apiVersion: String = "26.3"): UpdatablePlugin {
        val jar = TestJars.paper(plugins.resolve("$id-$version-all.jar"), id, version, apiVersion)
        return UpdatablePlugin.from(PluginDescriptors.read(jar), jar)
    }

    @Test
    fun `latest policy stages a newer release of the same line and major once`() = runBlocking {
        publish("v3.0.10", "surf-core-paper-3.0.10-all.jar" to TestJars.paper(source.resolve("a.jar"), "surf-core-paper", "3.0.10"))
        val plugin = installed("surf-core-paper", "3.0.9")

        val first = service(latestTag = "v3.0.10").update(listOf(plugin), null)
        assertInstanceOf(PluginUpdateResult.Staged::class.java, first.single())
        assertEquals(listOf(core), fetchedLatest)

        val second = service(latestTag = "v3.0.10").update(listOf(plugin), null)
        assertEquals(SkipReason.ALREADY_STAGED, (second.single() as PluginUpdateResult.Skipped).reason)
    }

    @Test
    fun `latest policy refuses major updates and other minecraft lines`() {
        assertEquals(
            LatestDecision.UpToDate,
            LatestDecision.decide(v("3.0.10"), v("3.0.10"), allowMajorUpdates = false)
        )
        assertEquals(
            SkipReason.MAJOR_UPDATE,
            (LatestDecision.decide(v("2.9.0"), v("3.0.0"), false) as LatestDecision.Skip).reason
        )
        assertEquals(LatestDecision.Update, LatestDecision.decide(v("2.9.0"), v("3.0.0"), true))
        assertEquals(
            SkipReason.OTHER_MINECRAFT_LINE,
            (LatestDecision.decide(v("1.21.11-2.77.0"), v("3.52.2"), true) as LatestDecision.Skip).reason
        )
        assertEquals(LatestDecision.Update, LatestDecision.decide(v("3.0.9"), v("3.0.10"), false))
    }

    @Test
    fun `non surf plugins are not looked up`() = runBlocking {
        val luckPerms = installed("LuckPerms", "5.4.0")
        val result = service().update(listOf(luckPerms), null).single()
        assertEquals(SkipReason.NO_REPOSITORY, (result as PluginUpdateResult.Skipped).reason)
        assertTrue(fetchedLatest.isEmpty())
    }

    @Test
    fun `manifest pins exact versions, rolls back and installs missing plugins of the platform`() = runBlocking {
        val rollback = TestJars.paper(source.resolve("old.jar"), "surf-core-paper", "3.0.8")
        publish("v3.0.8", "surf-core-paper-3.0.8-all.jar" to rollback)
        val redis = TestJars.paper(source.resolve("redis.jar"), "surf-redis-paper", "1.12.1")
        publish("1.12.1", "surf-redis-paper-1.12.1-all.jar" to redis)

        val manifest = UpdateManifest.parse(
            """
            plugins:
              surf-core-paper:
                version: 3.0.8
                sha256: ${StagedUpdates.sha256(rollback)}
              surf-redis-paper:
                version: 1.12.1
                platform: paper
              surf-core-velocity:
                version: 3.0.8
                platform: velocity
            """.trimIndent()
        )
        val results = service().update(listOf(installed("surf-core-paper", "3.0.9")), manifest)

        assertEquals(2, results.size)
        assertTrue(results.all { it is PluginUpdateResult.Staged }, results.toString())
        // surf-redis-paper has no v-tag: the plain tag is tried next.
        assertEquals(listOf("1.12.1", "v1.12.1", "v3.0.8"), fetchedTags.sorted())

        val applied = StagedUpdates(plugins).applyAll().map { it.pluginId }.sorted()
        assertEquals(listOf("surf-core-paper", "surf-redis-paper"), applied)
    }

    @Test
    fun `manifest leaves matching versions alone`() = runBlocking {
        val manifest = UpdateManifest.parse("plugins:\n  surf-core-paper: 3.0.9\n")
        val result = service().update(listOf(installed("surf-core-paper", "3.0.9")), manifest).single()
        assertInstanceOf(PluginUpdateResult.UpToDate::class.java, result)
        assertTrue(fetchedTags.isEmpty())
    }

    @Test
    fun `a staged update that is no longer the target is dropped`() = runBlocking {
        publish("v3.0.10", "surf-core-paper-3.0.10-all.jar" to TestJars.paper(source.resolve("a.jar"), "surf-core-paper", "3.0.10"))
        val plugin = installed("surf-core-paper", "3.0.9")
        service(latestTag = "v3.0.10").update(listOf(plugin), null)

        // The network pins the installed version (rollback of the rollout): nothing may be installed.
        val pinned = UpdateManifest.parse("plugins:\n  surf-core-paper: 3.0.9\n")
        val result = service().update(listOf(plugin), pinned).single()
        assertInstanceOf(PluginUpdateResult.UpToDate::class.java, result)
        assertTrue(StagedUpdates(plugins).applyAll().isEmpty())
        assertTrue(Files.isRegularFile(plugin.jarPath))
    }

    @Test
    fun `manifest leaves held back plugins alone instead of installing a second jar`() = runBlocking {
        publish("v1.2.0", "surf-x-paper-1.2.0-all.jar" to TestJars.paper(source.resolve("x.jar"), "surf-x-paper", "1.2.0"))
        installed("surf-x-paper", "1.1.0")
        val manifest = UpdateManifest.parse(
            """
            plugins:
              surf-x-paper:
                version: 1.2.0
                platform: paper
            """.trimIndent()
        )

        // The scanner leaves ignored and duplicate plugins out of the list and reports them as held back.
        val result = service().update(emptyList(), manifest, heldBack = setOf("Surf-X-Paper")).single()
        assertEquals(SkipReason.HELD_BACK, (result as PluginUpdateResult.Skipped).reason)
        assertTrue(fetchedTags.isEmpty())
        assertTrue(StagedUpdates(plugins).applyAll().isEmpty())
        assertEquals(listOf("surf-x-paper-1.1.0-all.jar"), Files.list(plugins).use { paths ->
            paths.filter { it.fileName.toString().endsWith(".jar") }.map { it.fileName.toString() }.toList()
        })
    }

    @Test
    fun `a staged update of a plugin the check no longer considers is dropped`() = runBlocking {
        publish("v3.0.10", "surf-core-paper-3.0.10-all.jar" to TestJars.paper(source.resolve("a.jar"), "surf-core-paper", "3.0.10"))
        val plugin = installed("surf-core-paper", "3.0.9")
        service(latestTag = "v3.0.10").update(listOf(plugin), null)

        // A manifest that does not list the plugin leaves it alone: also its staged update.
        val manifest = UpdateManifest.parse("plugins:\n  surf-redis-paper: 1.12.1\n")
        assertTrue(service().update(listOf(plugin), manifest).isEmpty())
        assertTrue(StagedUpdates(plugins).applyAll().isEmpty())

        // Same for a plugin that is now ignored (the scanner leaves it out).
        service(latestTag = "v3.0.10").update(listOf(plugin), null)
        assertTrue(service(latestTag = "v3.0.10").update(emptyList(), null).isEmpty())
        assertTrue(StagedUpdates(plugins).applyAll().isEmpty())
        assertTrue(Files.isRegularFile(plugin.jarPath))
    }

    private fun v(value: String) = checkNotNull(Version.parse(value))
}
