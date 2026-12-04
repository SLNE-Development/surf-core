package dev.slne.surf.core.paper.essentials.util.util

import java.nio.file.Path
import java.util.*
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import net.kyori.adventure.nbt.BinaryTagIO
import net.kyori.adventure.nbt.BinaryTagIO.Compression.GZIP
import net.kyori.adventure.nbt.CompoundBinaryTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class PlayerDataFileTest {
    @TempDir
    lateinit var dir: Path

    private fun playerFile(): Path = dir.resolve("${UUID.randomUUID()}.dat").also {
        val data = CompoundBinaryTag.builder()
            .putString("Inventory", "kept")
            .putInt("playerGameType", 0)
            .build()
        BinaryTagIO.writer().write(data, it, GZIP)
    }

    private fun read(file: Path) = BinaryTagIO.unlimitedReader().read(file, GZIP)

    @Test
    fun `location round trip keeps the other data`() {
        val file = playerFile()
        val world = UUID.randomUUID()

        assertTrue(writeOfflineLocation(file, 1.5, 64.0, -3.25, 90f, -10f, world))

        assertEquals(StoredLocation(world, 1.5, 64.0, -3.25, 90f, -10f), readOfflineLocation(file))
        assertEquals("kept", read(file).getString("Inventory"))
        assertEquals(listOf(file), dir.listDirectoryEntries(), "no temporary file is left behind")
    }

    @Test
    fun `game mode is written`() {
        val file = playerFile()

        assertTrue(writeOfflineGameMode(file, 3))

        assertEquals(3, read(file).getInt("playerGameType"))
        assertEquals("kept", read(file).getString("Inventory"))
    }

    @Test
    fun `a missing file is reported, not created`() {
        val file = dir.resolve("${UUID.randomUUID()}.dat")

        assertFalse(writeOfflineLocation(file, 0.0, 0.0, 0.0, 0f, 0f, UUID.randomUUID()))
        assertFalse(writeOfflineGameMode(file, 1))
        assertNull(readOfflineLocation(file))
        assertFalse(file.exists())
    }
}
