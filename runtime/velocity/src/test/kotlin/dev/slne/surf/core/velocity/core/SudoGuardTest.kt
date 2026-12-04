package dev.slne.surf.core.velocity.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SudoGuardTest {
    @Test
    fun `permission commands are blocked by their exact label`() {
        assertEquals("lp", blockedSudoCommand("lp user Steve permission set *"))
        assertEquals("op", blockedSudoCommand("/op Steve"))
        assertEquals("op", blockedSudoCommand("minecraft:op Steve"))
        assertEquals("luckperms", blockedSudoCommand("  LuckPerms:LuckPerms  user Steve"))
    }

    @Test
    fun `execute chains are checked after every run`() {
        assertEquals("lp", blockedSudoCommand("execute as @a run lp user Steve parent set admin"))
        assertEquals("deop", blockedSudoCommand("execute if entity @a run execute run minecraft:deop Steve"))
    }

    @Test
    fun `other commands, also with a blocked prefix, pass`() {
        assertNull(blockedSudoCommand("lpx reload"))
        assertNull(blockedSudoCommand("permute 1 2"))
        assertNull(blockedSudoCommand("say lp is great"))
        assertNull(blockedSudoCommand(""))
    }
}
