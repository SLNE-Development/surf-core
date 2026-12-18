package dev.slne.surf.core.core.client.config

import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.playtime.config.PlaytimeConfig
import dev.slne.surf.core.core.client.queue.config.SurfQueueConfig
import dev.slne.surf.core.core.common.config.ConfigEntry
import dev.slne.surf.core.core.common.config.ConfigIdentity
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteExisting
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir

class FileConfigTest {
    @TempDir
    lateinit var folder: Path

    private val rpc = FakeConfigRpc()
    private val file get() = folder.resolve("queue").resolve("config.yml")

    private suspend fun start() {
        ConfigStore.rpcOverride = rpc
        ConfigStore.start(ConfigIdentity("lobby01", "lobby"), folder, timeout = 100.milliseconds)
    }

    private suspend fun register() = FileConfigs.register<SurfQueueConfig>("queue", file, "server")

    private fun stored(scope: String, value: String, author: String = "admin") {
        rpc.entries += ConfigEntry("queue", scope, "server.max-transfers-per-second", value, 1, author)
    }

    @AfterEach
    fun reset() = ConfigStore.resetForTests()

    @Test
    fun `a missing file is written with the values the store has for this server`() = runBlocking {
        stored("global", "30")
        stored("category:lobby", "40")
        stored("server:lobby01", "50")
        stored("server:lobby02", "60")
        rpc.entries += ConfigEntry("queue", "global", "server.removedKey", "1", 1, "admin")
        val before = rpc.entries.toList()
        start()

        assertEquals(50, register().value.maxTransfersPerSecond)
        assertTrue("50" in file.readText(), file.readText())
        assertFalse("removedKey" in file.readText(), file.readText())
        assertEquals(listOf("config.yml"), file.parent.toFile().list()!!.toList())
        // Other servers still take their values from the store.
        assertEquals(before, rpc.entries)
        assertFalse(folder.resolve("cache").resolve("effective").resolve("queue.server.json").exists())
    }

    @Test
    fun `an existing file wins over the store`() = runBlocking {
        stored("server:lobby01", "50")
        file.parent.createDirectories()
        file.writeText("max-transfers-per-second: 7\n")
        start()

        assertEquals(7, register().value.maxTransfersPerSecond)
    }

    @Test
    fun `without the store the cached values are used and the file is written once it answers`() = runBlocking {
        stored("server:lobby01", "50")
        start()
        ConfigStore.resetForTests()

        rpc.reachable = false
        start()
        val config = register()
        var changed: SurfQueueConfig? = null
        config.onChange { changed = it }
        assertEquals(50, config.value.maxTransfersPerSecond)
        assertFalse(file.exists())
        assertFalse(config.update { it.copy(maxTransfersPerSecond = 1) }, "the stored values are not known yet")
        assertFalse(file.exists())

        rpc.reachable = true
        rpc.set("queue", "server:lobby01", "server.max-transfers-per-second", "55", "admin")
        ConfigStore.syncOnce()
        assertTrue(file.exists())
        assertEquals(55, config.value.maxTransfersPerSecond)
        assertEquals(55, changed?.maxTransfersPerSecond)
    }

    @Test
    fun `an invalid file is left alone and the previous values stay`() = runBlocking {
        stored("global", "30")
        file.parent.createDirectories()
        val broken = "max-transfers-per-second: [oops\n"
        file.writeText(broken)
        start()

        val config = register()
        assertEquals(30, config.value.maxTransfersPerSecond)
        assertFalse(config.reload())
        assertFalse(config.update { it.copy(maxTransfersPerSecond = 1) })
        assertEquals(broken, file.readText())

        file.writeText("max-transfers-per-second: 8\n")
        assertTrue(config.reload())
        assertEquals(8, config.value.maxTransfersPerSecond)

        file.writeText(broken)
        assertFalse(config.reload())
        assertEquals(8, config.value.maxTransfersPerSecond)
    }

    @Test
    fun `stored values that do not fit fall back to the defaults`() = runBlocking {
        stored("global", "\"many\"")
        start()

        assertEquals(SurfQueueConfig(), register().value)
        assertTrue(file.exists())
    }

    @Test
    fun `an update keeps edits of the file and is saved`() = runBlocking {
        start()
        val config = register()
        file.writeText("max-transfers-per-second: 9\n")

        assertTrue(config.update { it.copy(maxTransfersPerSecond = it.maxTransfersPerSecond + 1) })
        assertEquals(10, config.value.maxTransfersPerSecond)
        assertTrue("10" in file.readText())

        // Deleted: written again from the store.
        file.deleteExisting()
        assertTrue(config.reload())
        assertTrue(file.exists())
        assertEquals(SurfQueueConfig(), config.value)
    }

    @Test
    fun `a whole feature without a section is taken over too`() = runBlocking {
        start()
        val playtime = folder.resolve("playtime").resolve("config.yml")
        assertEquals(PlaytimeConfig(), FileConfigs.register<PlaytimeConfig>("playtime", playtime).value)
        assertTrue(playtime.exists())
        assertThrows<IllegalArgumentException> { FileConfigs.register<PlaytimeConfig>("chat", playtime) }
        Unit
    }

    @Test
    fun `the config commands refuse what is in a file and leave the rest of the feature alone`() = runBlocking {
        stored("global", "30")
        rpc.entries += ConfigEntry("queue", "global", "proxy", "{\"a\":1}", 1, "admin")
        start()
        val before = rpc.entries.toList()

        val refused = listOf(
            ConfigCommands.set("en", "queue", "server.max-transfers-per-second 5", "admin"),
            ConfigCommands.reset("en", "queue", "server", "admin"),
            ConfigCommands.get("en", "queue", "server"),
            ConfigCommands.get("en", "vanish", ""),
            ConfigCommands.set("en", "vanish", "spoofConnectionMessages false", "admin"),
            ConfigCommands.export("en", "minimap", ""),
            ConfigCommands.import("en", "discord-link", "", "admin"),
        )
        assertTrue(refused.all { it is CommandOutcome.Failure }, refused.toString())
        assertEquals(before, rpc.entries)

        assertTrue(ConfigCommands.export("en", "queue", "") is CommandOutcome.Reply)
        val exported = folder.resolve("config-export").resolve("queue.yml")
        assertTrue("proxy" in exported.readText())
        assertFalse("server" in exported.readText(), exported.readText())

        exported.writeText("server:\n  max-transfers-per-second: 5\n")
        assertTrue(ConfigCommands.import("en", "queue", "", "admin") is CommandOutcome.Failure)
        assertTrue(ConfigCommands.set("en", "queue", "proxy.a 2", "admin") is CommandOutcome.Reply)
        assertFalse(FileConfigs.manages("queue", null))
        assertTrue(FileConfigs.manages("essentials", "minestom.spawn"))
        assertFalse(FileConfigs.manages("essentials", "restart"))
    }
}
