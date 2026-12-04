package dev.slne.surf.core.launcher.server.updater

import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PluginRepositoryMappingsTest {
    private fun resolve(id: String, url: String? = null) =
        PluginRepositoryMappings.resolve(UpdatablePlugin(id, "1.0.0", Path.of("$id.jar"), sourceUrl = url))

    private fun assertTarget(id: String, repository: String, prefix: String, url: String? = null) {
        val target = checkNotNull(resolve(id, url)) { id }
        assertEquals("SLNE-Development/$repository", target.repository.fullName, id)
        assertEquals(prefix, target.assetPrefix, id)
    }

    @Test
    fun `naming convention per platform`() {
        assertTarget("surf-core-paper", "surf-core", "surf-core-paper")
        assertTarget("surf-core-velocity", "surf-core", "surf-core-velocity")
        assertTarget("surf-core-minestom", "surf-core", "surf-core-minestom")
        assertTarget("surf-redis-minestom", "surf-redis", "surf-redis-minestom")
    }

    @Test
    fun `surf-api jars on paper and velocity`() {
        assertTarget("surf-paper-api", "surf-api", "surf-api-paper-server")
        assertTarget("surf-api-velocity", "surf-api", "surf-api-velocity-server")
    }

    @Test
    fun `api and server are dropped only as whole segments`() {
        assertTarget("surf-apiary-paper", "surf-apiary", "surf-apiary-paper")
        assertTarget("surf-clan-api-paper", "surf-clan", "surf-clan-paper")
        assertTarget("surf-skill-paper", "surf-skills", "surf-skill-paper")
    }

    @Test
    fun `descriptor url of the organisation wins`() {
        assertTarget("surf-thing-paper", "surf-other", "surf-thing-paper", "https://github.com/SLNE-Development/surf-other")
        assertTarget("surf-thing-paper", "surf-other", "surf-thing-paper", "https://github.com/slne-development/surf-other.git")
        // Foreign or non-repository URLs fall back to the naming convention.
        assertTarget("surf-thing-paper", "surf-thing", "surf-thing-paper", "https://slne.dev")
        assertTarget("surf-thing-paper", "surf-thing", "surf-thing-paper", "https://github.com/someone/surf-thing")
        assertTarget("surf-thing-paper", "surf-thing", "surf-thing-paper", "http://github.com/SLNE-Development/x")
    }

    @Test
    fun `plugins outside the surf naming are not resolved`() {
        assertNull(resolve("LuckPerms"))
        assertNull(resolve("miniplaceholders"))
    }
}
