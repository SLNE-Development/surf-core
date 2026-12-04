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

        assertEquals(listOf(visible, zombie), visibleTo(sender, listOf(vanished, visible, zombie), visibility))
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
}
