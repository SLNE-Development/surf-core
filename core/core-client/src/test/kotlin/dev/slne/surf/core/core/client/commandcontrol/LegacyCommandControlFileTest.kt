package dev.slne.surf.core.core.client.commandcontrol

import dev.slne.surf.core.core.common.commandcontrol.rpc.LegacyCommandGroup
import java.nio.file.Path
import kotlin.io.path.readText
import kotlin.io.path.writeText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class LegacyCommandControlFileTest {
    @TempDir
    lateinit var dir: Path

    @Test
    fun `reads the former config without changing it`() {
        val file = dir.resolve("config.yml")
        val text = """
            bypass-permission: surf.commandcontrol.bypass
            allow-slash-commands: true
            allowed-commands:
              friend:
                permission: surf.core.command.friend
                commands: [friend]
              msg:
                permission: surf.core.command.msg
                commands:
                  - msg
                  - w
              broken:
                commands: [x]
        """.trimIndent()
        file.writeText(text)

        val legacy = LegacyCommandControlFile.read(file)

        assertEquals("surf.commandcontrol.bypass", legacy.bypassPermission)
        assertEquals(true, legacy.allowSlashCommands)
        assertEquals(
            listOf(
                LegacyCommandGroup("friend", "surf.core.command.friend", listOf("friend")),
                LegacyCommandGroup("msg", "surf.core.command.msg", listOf("msg", "w")),
            ),
            legacy.groups,
        )
        assertEquals(text, file.readText())
    }
}
