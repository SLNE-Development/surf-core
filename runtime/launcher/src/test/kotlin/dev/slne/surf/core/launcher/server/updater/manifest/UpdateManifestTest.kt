package dev.slne.surf.core.launcher.server.updater.manifest

import dev.slne.surf.core.launcher.server.platform.ServerPlatform
import java.io.IOException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class UpdateManifestTest {
    @Test
    fun `full and short entries`() {
        val manifest = UpdateManifest.parse(
            """
            plugins:
              surf-core-paper:
                version: 3.0.10
                sha256: sha256:${"B".repeat(64)}
                repository: SLNE-Development/surf-core
                asset: surf-core-paper-3.0.10-all.jar
                platform: paper
              surf-redis-paper: 1.12.1
            """.trimIndent()
        )

        val core = checkNotNull(manifest.entry("SURF-CORE-PAPER"))
        assertEquals("3.0.10", core.version.normalized)
        assertEquals("b".repeat(64), core.sha256)
        assertEquals("SLNE-Development/surf-core", core.repository?.fullName)
        assertEquals("surf-core-paper-3.0.10-all.jar", core.asset)
        assertEquals(ServerPlatform.PAPER, core.platform)
        assertEquals(listOf("v3.0.10", "3.0.10"), core.candidateTags)

        val redis = checkNotNull(manifest.entry("surf-redis-paper"))
        assertEquals("1.12.1", redis.version.normalized)
        assertNull(redis.platform)
    }

    @Test
    fun `json manifests work too`() {
        val manifest = UpdateManifest.parse("""{"plugins": {"surf-core-velocity": {"version": "3.0.10", "tag": "3.0.10"}}}""")
        assertEquals(listOf("3.0.10"), manifest.entry("surf-core-velocity")?.candidateTags)
    }

    @Test
    fun `invalid entries are rejected as a whole`() {
        assertThrows<IOException> { UpdateManifest.parse("plugins:\n  a:\n    sha256: x\n") }
        assertThrows<IOException> { UpdateManifest.parse("plugins:\n  a:\n    version: 1.0.0\n    sha256: abc\n") }
        assertThrows<IOException> { UpdateManifest.parse("plugins:\n  a:\n    version: 1.0.0\n    asset: ../x.jar\n") }
        assertThrows<IOException> { UpdateManifest.parse("plugins:\n  a:\n    version: 1.0.0\n    platform: bukkit\n") }
        assertThrows<IOException> { UpdateManifest.parse("other: 1\n") }
    }
}
