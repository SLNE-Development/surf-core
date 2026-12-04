package dev.slne.surf.core.launcher.server.updater.github

import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class ReleaseJsonTest {
    @TempDir
    lateinit var directory: Path

    private val sha = "a".repeat(64)

    @Test
    fun `release with assets, sizes and digests`() {
        val release = ReleaseJson.parse(
            """
            {
              "tag_name": "v3.0.10",
              "html_url": "https://github.com/SLNE-Development/surf-core/releases/tag/v3.0.10",
              "assets": [
                {"id": 1, "name": "surf-core-paper-3.0.10-all.jar", "size": 1234,
                 "url": "https://api.github.com/repos/SLNE-Development/surf-core/releases/assets/1",
                 "digest": "sha256:${sha.uppercase()}"},
                {"id": 2, "name": "old.jar", "size": 0,
                 "url": "https://api.github.com/repos/SLNE-Development/surf-core/releases/assets/2"}
              ]
            }
            """.trimIndent().toByteArray()
        )

        assertEquals("v3.0.10", release.tagName)
        assertEquals(2, release.assets.size)
        assertEquals(1234L, release.assets[0].size)
        assertEquals(sha, release.assets[0].sha256)
        assertNull(release.assets[1].size)
        assertNull(release.assets[1].sha256)
    }

    @Test
    fun `only sha256 digests are used`() {
        assertNull(ReleaseJson.parseDigest("sha512:abc"))
        assertNull(ReleaseJson.parseDigest("sha256:xyz"))
        assertEquals(sha, ReleaseJson.parseDigest("sha256:$sha"))
    }

    @Test
    fun `etag cache survives a restart and ignores a broken file`() {
        val file = directory.resolve("cache.json")
        val cache = ReleaseCache(file)
        cache.put("https://api.github.com/repos/a/b/releases/latest", "\"etag-1\"", "{}".toByteArray())
        cache.persist()

        val reloaded = ReleaseCache(file).get("https://api.github.com/repos/a/b/releases/latest")
        assertEquals("\"etag-1\"", reloaded?.etag)
        assertArrayEquals("{}".toByteArray(), reloaded?.body)

        file.toFile().writeText("not json")
        assertNull(ReleaseCache(file).get("https://api.github.com/repos/a/b/releases/latest"))
    }
}
