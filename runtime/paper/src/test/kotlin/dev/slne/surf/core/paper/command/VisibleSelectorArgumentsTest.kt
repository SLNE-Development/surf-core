package dev.slne.surf.core.paper.command

import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.lang.reflect.Proxy
import java.util.*
import org.bukkit.command.CommandSender
import org.bukkit.command.ConsoleCommandSender
import org.bukkit.command.ProxiedCommandSender
import org.bukkit.entity.Player
import org.bukkit.entity.Zombie
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VisibleSelectorArgumentsTest {
    private val vanishedUuid = UUID.randomUUID()

    /** Vanished with priority 5. */
    private val visibility = PlayerVisibility { if (it == vanishedUuid) 5 else null }

    private fun player(uuid: UUID = UUID.randomUUID(), vararg permissions: String): Player =
        Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { proxy, method, args ->
            when (method.name) {
                "getUniqueId" -> uuid
                "hasPermission" -> (args[0] as? String ?: args[0].toString()) in permissions
                "getEffectivePermissions" -> emptySet<Any>()
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args[0]
                "toString" -> "FakePlayer"
                else -> throw UnsupportedOperationException(method.name)
            }
        } as Player

    private inline fun <reified T : Any> fake(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
            when (method.name) {
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args[0]
                else -> throw UnsupportedOperationException(method.name)
            }
        } as T

    private fun proxied(caller: CommandSender, callee: CommandSender): ProxiedCommandSender =
        Proxy.newProxyInstance(ProxiedCommandSender::class.java.classLoader, arrayOf(ProxiedCommandSender::class.java)) { _, method, _ ->
            when (method.name) {
                "getCaller" -> caller
                "getCallee" -> callee
                else -> throw UnsupportedOperationException(method.name)
            }
        } as ProxiedCommandSender

    private val vanished = player(vanishedUuid)
    private val visible = player()
    private val zombie = fake<Zombie>()

    @Test
    fun `a selector leaves out the vanished player for a normal sender`() {
        val sender = player()

        assertEquals(listOf(visible, zombie), listOf(vanished, visible, zombie).filterNot { hiddenFrom(sender, it, visibility) })
        assertTrue(hiddenFrom(sender, vanished, visibility))
    }

    @Test
    fun `staff with a high enough priority, the bypass and the console keep the vanished player`() {
        val bypass = player(UUID.randomUUID(), CorePermissions.Vanish.VANISH_BYPASS)

        assertFalse(hiddenFrom(bypass, vanished, visibility))
        assertFalse(hiddenFrom(fake<ConsoleCommandSender>(), vanished, visibility))
        assertFalse(hiddenFrom(vanished, vanished, visibility), "the vanished player selects themself")
    }

    @Test
    fun `execute as decides by the caller, not by the entity it runs as`() {
        val normal = player()
        val bypass = player(UUID.randomUUID(), CorePermissions.Vanish.VANISH_BYPASS)

        assertTrue(hiddenFrom(proxied(normal, bypass), vanished, visibility))
        assertFalse(hiddenFrom(proxied(bypass, normal), vanished, visibility))
    }

    @Test
    fun `entities other than players are never filtered`() {
        assertFalse(hiddenFrom(player(), zombie, visibility))
    }

    // ---- resolveVisible: hidden players leave the pool before sort and limit -------------------

    private data class Target(val name: String, val distance: Int, val hidden: Boolean = false)

    private val admin = Target("Admin", distance = 1, hidden = true)
    private val alice = Target("Alice", distance = 2)
    private val bob = Target("Bob", distance = 3)
    private val world = listOf(admin, alice, bob)

    /** A tiny vanilla: `@p` = nearest one, `@a[limit=n]` = first n by distance, `name=!"x"` excludes. */
    private fun fakeVanilla(selector: String): List<Target> {
        val excluded = Regex("name=!\"([^\"]*)\"").findAll(selector).map { it.groupValues[1] }.toSet()
        val limit = when {
            selector.startsWith("@p") -> 1
            else -> Regex("limit=([0-9]+)").find(selector)?.groupValues?.get(1)?.toInt() ?: Int.MAX_VALUE
        }
        return world.filterNot { it.name in excluded }.sortedBy { it.distance }.take(limit)
    }

    private fun resolve(input: String, calls: MutableList<String> = mutableListOf()) =
        resolveVisible(input, fakeVanilla(input), { it.hidden }, { it.name }) { calls += it; fakeVanilla(it) }

    @Test
    fun `@p picks the nearest visible player when the nearest is hidden`() {
        assertEquals(listOf(alice), resolve("@p"))
    }

    @Test
    fun `a limit still returns that many visible entities`() {
        assertEquals(listOf(alice, bob), resolve("@a[limit=2]"))
    }

    @Test
    fun `a selector that only matched hidden players matches nothing`() {
        val onlyAdmin = resolveVisible("@p", listOf(admin), { it.hidden }, { it.name }) { emptyList() }
        assertEquals(emptyList<Target>(), onlyAdmin)
    }

    @Test
    fun `a plain name is not resolved again`() {
        val calls = mutableListOf<String>()
        assertEquals(emptyList<Target>(), resolveVisible("Admin", listOf(admin), { it.hidden }, { it.name }) { calls += it; world })
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `a selector without hidden players is not resolved again`() {
        val calls = mutableListOf<String>()
        resolveVisible("@a", listOf(alice, bob), { it.hidden }, { it.name }) { calls += it; world }
        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun `a failing re-resolution never returns the hidden player`() {
        val result = resolveVisible("@e[name=Admin]", listOf(admin, alice), { it.hidden }, { it.name }) { error("inapplicable option") }
        assertEquals(listOf(alice), result)
    }

    @Test
    fun `names that do not exclude the hidden player stop the loop`() {
        val calls = mutableListOf<String>()
        val result = resolveVisible("@p", listOf(admin), { it.hidden }, { it.name }) { calls += it; listOf(admin) }
        assertEquals(emptyList<Target>(), result)
        assertEquals(1, calls.size)
    }

    @Test
    fun `excluded names are added to the selector's options`() {
        assertEquals("@r[name=!\"Admin\"]", excludingNames("@r", listOf("Admin")))
        assertEquals("@e[name=!\"A\",name=!\"B\"]", excludingNames("@e[]", listOf("A", "B")))
        assertEquals(
            "@e[type=player,nbt={a:[1,2]},name=!\"Admin\"]",
            excludingNames("@e[type=player,nbt={a:[1,2]}] ", listOf("Admin")),
        )
    }
}
