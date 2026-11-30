package dev.slne.surf.core.paper.essentials.util.world

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class WorldFolderNameTest {
    @Test
    fun `plain names are valid`() {
        assertTrue(isValidWorldFolderName("world"))
        assertTrue(isValidWorldFolderName("world_nether"))
        assertTrue(isValidWorldFolderName("Event-2026"))
        assertTrue(isValidWorldFolderName("a".repeat(MAX_WORLD_FOLDER_NAME_LENGTH)))
    }

    @Test
    fun `path traversal is rejected`() {
        assertFalse(isValidWorldFolderName(".."))
        assertFalse(isValidWorldFolderName("."))
        assertFalse(isValidWorldFolderName("../world"))
        assertFalse(isValidWorldFolderName("world/../../plugins"))
    }

    @Test
    fun `separators and absolute paths are rejected`() {
        assertFalse(isValidWorldFolderName("a/b"))
        assertFalse(isValidWorldFolderName("a\\b"))
        assertFalse(isValidWorldFolderName("/etc"))
        assertFalse(isValidWorldFolderName("C:\\world"))
        assertFalse(isValidWorldFolderName("C:world"))
    }

    @Test
    fun `odd characters, empty and too long names are rejected`() {
        assertFalse(isValidWorldFolderName(""))
        assertFalse(isValidWorldFolderName("my world"))
        assertFalse(isValidWorldFolderName("wörld"))
        assertFalse(isValidWorldFolderName("world.old"))
        assertFalse(isValidWorldFolderName("a".repeat(MAX_WORLD_FOLDER_NAME_LENGTH + 1)))
    }

    @Test
    fun `reserved device names are rejected`() {
        assertFalse(isValidWorldFolderName("CON"))
        assertFalse(isValidWorldFolderName("nul"))
        assertFalse(isValidWorldFolderName("com1"))
    }
}
