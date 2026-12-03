package dev.slne.surf.core.launcher.server

import dev.slne.surf.core.launcher.api.LauncherConstants
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class StartupCommandTest {
    private val flag = "-D${LauncherConstants.PROPERTY_LAUNCHED_BY_CORE}"

    @Test
    fun `quotes inside a word stay one argument`() {
        assertEquals(
            listOf("java", "-Dkey=a b", "-jar", "server.jar"),
            StartupCommand.tokenize("""java -Dkey="a b" -jar server.jar""")
        )
        assertEquals(listOf("a b", "c'd"), StartupCommand.tokenize("""'a b' "c'd""""))
        assertEquals(listOf("a b"), StartupCommand.tokenize("""a\ b"""))
        assertEquals(listOf(""), StartupCommand.tokenize("\"\""))
    }

    @Test
    fun `unclosed quotes are rejected`() {
        assertThrows<IllegalArgumentException> { StartupCommand.tokenize("java \"-jar") }
    }

    @Test
    fun `java commands get the marker right after the executable`() {
        val result = StartupCommand.build("java -jar server.jar --nogui", emptyList(), emptyMap())
        assertEquals(listOf("java", flag, "-jar", "server.jar", "--nogui"), result.command)

        val absolute = StartupCommand.build("/usr/bin/java -jar s.jar", emptyList(), emptyMap())
        assertEquals(flag, absolute.command[1])
    }

    @Test
    fun `scripts do not get the system property as argument`() {
        val result = StartupCommand.build("./start.sh --nogui", emptyList(), emptyMap())
        assertEquals(listOf("./start.sh", "--nogui"), result.command)
    }

    @Test
    fun `without lifecycle announcements no marker is set`() {
        val result = StartupCommand.build("java -jar s.jar", emptyList(), emptyMap(), marker = false)
        assertEquals(listOf("java", "-jar", "s.jar"), result.command)

        val environment = mutableMapOf(LauncherConstants.ENV_LAUNCHED_BY_CORE to "true")
        StartupCommand.prepareEnvironment(environment, marker = false)
        assertFalse(LauncherConstants.ENV_LAUNCHED_BY_CORE in environment)
    }

    @Test
    fun `an existing marker is not added twice`() {
        val result = StartupCommand.build("java $flag -jar s.jar", emptyList(), emptyMap())
        assertEquals(1, result.command.count { it == flag })
    }

    @Test
    fun `argument list wins and placeholders are filled from the environment`() {
        val result = StartupCommand.build(
            command = "ignored",
            arguments = listOf("java", "-Xmx\${SERVER_MEMORY}M", "-jar", "\${JAR}"),
            environment = mapOf("SERVER_MEMORY" to "4096")
        )
        assertEquals(listOf("java", flag, "-Xmx4096M", "-jar", "\${JAR}"), result.command)
        assertEquals(setOf("JAR"), result.unresolvedPlaceholders)
    }

    @Test
    fun `an empty command fails with a clear message`() {
        val exception = assertThrows<IllegalArgumentException> {
            StartupCommand.build("   ", emptyList(), emptyMap())
        }
        assertTrue("empty" in exception.message.orEmpty())
    }

    @Test
    fun `the server environment carries the marker but not the launcher's secrets`() {
        val environment = mutableMapOf(
            "SURF_GITHUB_TOKEN" to "secret",
            "SURF_GITHUB_TOKEN_FILE" to "/run/secrets/token",
            "PATH" to "/bin"
        )
        StartupCommand.prepareEnvironment(environment)
        assertEquals("true", environment[LauncherConstants.ENV_LAUNCHED_BY_CORE])
        assertFalse("SURF_GITHUB_TOKEN" in environment)
        assertFalse("SURF_GITHUB_TOKEN_FILE" in environment)
        assertEquals("/bin", environment["PATH"])
    }
}
