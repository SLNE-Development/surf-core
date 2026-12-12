package dev.slne.surf.core.core.common.commandcontrol

import dev.slne.surf.core.core.common.config.ConfigIdentity
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.function.Executable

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

    @Test
    fun `defaults open the former essentials and network labels and the vanish alias to their own permission`() {
        val expected = mapOf(
            CorePermissions.Vanish.TEAM_VANISH to listOf("vanish", "v"),
            CorePermissions.Essentials.RESTART_COMMAND to listOf("restart"),
            CorePermissions.Essentials.GOD_COMMAND to listOf("god"),
            CorePermissions.Essentials.SPEED_COMMAND to listOf("speed"),
            CorePermissions.Essentials.TELEPORT_RANDOM_COMMAND to listOf("teleportrandom", "tpr"),
            CorePermissions.Essentials.TELEPORT_TOP_COMMAND to listOf("teleporttop", "tptop", "top"),
            CorePermissions.Essentials.TELEPORT_COMMAND_OFFLINE to listOf("teleportoffline", "tpo", "tpoff", "tpoffline"),
            CorePermissions.Essentials.GAME_MODE_COMMAND_OFFLINE to listOf("gamemodeoffline", "gmo", "gmoffline"),
            CorePermissions.Essentials.SKIN_CHANGE_COMMAND to listOf("skin"),
            CorePermissions.Essentials.HURT_COMMAND to listOf("hurt"),
            CorePermissions.Essentials.STRIKE_COMMAND to listOf("strike"),
            CorePermissions.Essentials.ITEM_EDIT_COMMAND to listOf("itemedit"),
            CorePermissions.Essentials.TOOL_COMMAND to listOf("tool"),
            CorePermissions.Essentials.SPAWNER_COMMAND to listOf("spawner"),
            CorePermissions.Essentials.WORLD_COMMAND to listOf("world"),
            CorePermissions.Essentials.SERIALIZE_ITEM_COMMAND to listOf("serializeitem"),
            CorePermissions.Essentials.TEST_SOUND_COMMAND to listOf("testsound"),
            CorePermissions.Essentials.REPAIR_COMMAND to listOf("repair"),
            CorePermissions.Essentials.FILLSTACK_COMMAND to listOf("fillstack"),
            CorePermissions.Essentials.KNIGHT_COMMAND to listOf("knight"),
            CorePermissions.Essentials.MAKE_SPECIAL_COMMAND to listOf("makespecial"),
            CorePermissions.Network.COMMAND_NETWORK_LIST to listOf("nlist"),
            CorePermissions.Network.COMMAND_INFO to listOf("ninfo"),
            CorePermissions.Network.COMMAND_NETWORK_SEND to listOf("nsend"),
            CorePermissions.Network.COMMAND_NETWORK_SERVER to listOf("nserver"),
            CorePermissions.Network.COMMAND_NETWORK_SERVER_MAX_PLAYERS to listOf("nmaxplayers"),
            CorePermissions.Network.COMMAND_LAST_SEEN to listOf("lastseen"),
            CorePermissions.Network.COMMAND_NETWORK_BROADCAST to listOf("nbroadcast"),
            CorePermissions.Network.COMMAND_NETWORK_TELEPORT to listOf("ntp"),
        )

        assertAll(expected.map { (permission, labels) ->
            Executable {
                val allowed = CommandGroups.allowedCommands(CommandControlDefaults.groups) { it == permission }
                assertTrue(allowed.containsAll(labels), "$permission opens $allowed, expected $labels")
            }
        })
    }
}
