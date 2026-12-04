package dev.slne.surf.core.core.common.commandcontrol

import dev.slne.surf.core.core.common.config.ConfigIdentity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CommandGroupsTest {
    private val identity = ConfigIdentity("event01", "event")

    private fun group(scope: String, name: String, permission: String, vararg commands: String) =
        CommandGroup(scope, name, permission, commands.toList())

    @Test
    fun `the most specific scope wins per group and empty groups switch it off`() {
        val groups = listOf(
            group("global", "friend", "surf.core.command.friend", "friend"),
            group("global", "msg", "surf.core.command.msg", "msg"),
            group("category:event", "msg", "surf.core.command.msg"),
            group("server:event01", "warp", "", "warp"),
            group("server:lobby01", "spawn", "", "spawn"),
            group("global", "warp", "surf.warp", "warp", "warps"),
        )

        val resolved = CommandGroups.resolve(groups, identity.scopes)

        assertEquals(listOf("friend", "warp"), resolved.map { it.name })
        assertEquals("server:event01", resolved.single { it.name == "warp" }.scope)
    }

    @Test
    fun `allowed commands follow permissions, empty permission is everybody`() {
        val groups = listOf(
            group("global", "friend", "surf.core.command.friend", "friend"),
            group("global", "team", "surf.core.team.vanish", "vanish"),
            group("server:event01", "warp", "", "warp"),
        )

        val allowed = CommandGroups.allowedCommands(groups) { it == "surf.core.command.friend" }

        assertEquals(setOf("friend", "warp"), allowed)
    }

    @Test
    fun `labels are normalised`() {
        assertEquals("friend", "/Friend add Notch".commandLabel)
        assertEquals("/wand", "//wand".commandLabel)
        assertEquals("minecraft:give", "/minecraft:give @s stone".commandLabel)
        assertEquals("msg", CommandGroups.normalize(" /MSG "))
    }

    @Test
    fun `registered labels keep their own slash`() {
        // WorldEdit registers `//wand` as `/wand`; the stored form of `//wand` is `/wand` too
        assertEquals("/wand", CommandGroups.label("/Wand"))
        assertEquals(CommandGroups.normalize("//wand"), CommandGroups.label("/wand"))
        assertEquals(setOf("/wand", "/set"), CommandGroups.slashCommands(listOf("/wand", "/Set", "wand", "worldedit:/wand", "msg")))
    }

    @Test
    fun `suggestions are only answered for allowed labels, with or without slash`() {
        val allowed = setOf("msg", "/wand")

        assertTrue(CommandGroups.suggestionAllowed("/msg No", allowed))
        assertTrue(CommandGroups.suggestionAllowed("msg No", allowed))
        assertTrue(CommandGroups.suggestionAllowed("//wand x", allowed))
        assertFalse(CommandGroups.suggestionAllowed("/secret arg", allowed))
        assertFalse(CommandGroups.suggestionAllowed("secret arg", allowed))
        assertFalse(CommandGroups.suggestionAllowed("/wand x", allowed), "`/wand x` is the label `wand`")
    }

    @Test
    fun `root suggestion requests are refused`() {
        val allowed = setOf("msg")

        for (request in listOf("", "/", "m", "/m", "/msg", "msg")) {
            assertFalse(CommandGroups.suggestionAllowed(request, allowed), request)
        }
    }

    @Test
    fun `defaults open the player commands to their own permission`() {
        val names = CommandControlDefaults.groups.map { it.name }
        assertEquals(names.toSet().size, names.size, "duplicate default group names")
        assertTrue(CommandControlDefaults.groups.all { CommandGroup.NAME_PATTERN.matches(it.name) && it.scope == "global" })
        val all = CommandGroups.allowedCommands(CommandControlDefaults.groups) { true }
        assertTrue(all.containsAll(listOf("friend", "clan", "msg", "r", "ignore", "playtime", "settings", "spawn", "surfcore")))
    }
}
