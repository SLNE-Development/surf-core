package dev.slne.surf.core.core.client.command

import dev.slne.surf.core.core.common.permission.CorePermissions
import java.lang.reflect.Modifier
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PermissionSchemeTest {

    /** The groups of the former surf-player features, which follow the surf-core scheme. */
    private val permissionGroups = listOf(
        CorePermissions.Chat, CorePermissions.Clan, CorePermissions.Connection,
        CorePermissions.ContentCreator, CorePermissions.Friends, CorePermissions.Minimap,
        CorePermissions.Nametag, CorePermissions.Playtime, CorePermissions.Profile,
        CorePermissions.Queue, CorePermissions.Settings, CorePermissions.Tab, CorePermissions.Vanish,
        CorePermissions.Join, CorePermissions.Maintenance, CorePermissions.DiscordLink,
    )

    /** Every public node of [group], by property name. */
    private fun nodesOf(group: Any): Map<String, String> =
        group.javaClass.declaredMethods
            .filter {
                Modifier.isPublic(it.modifiers) && it.name.startsWith("get") &&
                    it.parameterCount == 0 && it.returnType == String::class.java
            }
            .associate { it.name.removePrefix("get") to it.invoke(group) as String }

    private val allNodes get() = permissionGroups.flatMap { nodesOf(it).entries }

    @Test
    fun `every group has nodes`() {
        for (group in permissionGroups) assertTrue(nodesOf(group).isNotEmpty(), group.javaClass.simpleName)
    }

    @Test
    fun `every node follows the surf-core scheme`() {
        val scheme = Regex("""surf\.core\.(command|team|admin|[a-z]+)\.[a-z0-9.-]+""")

        for ((name, node) in allNodes) {
            assertTrue(scheme.matches(node), "$name = $node")
        }
    }

    @Test
    fun `nodes are lowercase and unique`() {
        val nodes = allNodes.map { it.value }

        for (node in nodes) assertEquals(node.lowercase(), node)
        assertEquals(nodes.size, nodes.toSet().size)
    }

    @Test
    fun `admin action nodes are below the admin root`() {
        for ((name, node) in allNodes.filter { it.key.startsWith("ADMIN_") }) {
            assertTrue(node.startsWith("${CorePermissions.Admin.ROOT}."), "$name = $node")
        }
    }

    @Test
    fun `perks are not below the player command root`() {
        // Perks outside essentials are not below surf.core.command, so a grant of player commands
        // never includes them. (The essentials perks are below it, which is why the default group
        // gets an explicit list and never the wildcard, see docs/command-migration.md.)
        val perks = listOf(
            CorePermissions.Clan.TAG_COLOR_FOREGROUND,
            CorePermissions.Clan.TAG_COLOR_BACKGROUND,
            CorePermissions.Clan.TAG_COLOR_SHADOW,
            CorePermissions.Playtime.OTHERS,
        )

        for (perk in perks) assertTrue(!perk.startsWith("surf.core.command."), perk)
    }
}
