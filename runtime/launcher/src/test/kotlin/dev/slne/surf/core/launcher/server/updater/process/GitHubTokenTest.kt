package dev.slne.surf.core.launcher.server.updater.process

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class GitHubTokenTest {
    @TempDir
    lateinit var directory: Path

    @Test
    fun `environment token wins over the token file`() {
        val file = directory.resolve("token")
        Files.writeString(file, "from-file\n")
        assertEquals("from-env", resolveGitHubToken(" from-env ", file.toString()))
        assertEquals("from-file", resolveGitHubToken("  ", file.toString()))
    }

    @Test
    fun `missing token means unauthenticated`() {
        val warnings = mutableListOf<String>()
        assertNull(resolveGitHubToken(null, null))
        assertNull(resolveGitHubToken(null, directory.resolve("missing").toString(), warnings::add))
        assertEquals(1, warnings.size)
    }

    @Test
    fun `legacy token in the config file is detected`() {
        val config = directory.resolve("core-launcher-config.yml")
        Files.writeString(config, "personal-access-token: \"\"\n")
        assertFalse(hasLegacyTokenInConfig(config))
        Files.writeString(config, "server-startup-command: java\npersonal-access-token: ghp_x\n")
        assertTrue(hasLegacyTokenInConfig(config))
    }
}
