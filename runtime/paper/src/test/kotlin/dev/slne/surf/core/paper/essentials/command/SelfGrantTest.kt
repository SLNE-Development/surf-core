package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.essentials.service.FakePlayerState
import dev.slne.surf.core.paper.essentials.service.fakePlayer
import java.lang.reflect.Proxy
import org.bukkit.command.CommandSender
import org.bukkit.command.ProxiedCommandSender
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SelfGrantTest {
    private val steve = fakePlayer(FakePlayerState())
    private val staff = fakePlayer(FakePlayerState())

    private fun proxied(caller: CommandSender, callee: CommandSender): ProxiedCommandSender =
        Proxy.newProxyInstance(ProxiedCommandSender::class.java.classLoader, arrayOf(ProxiedCommandSender::class.java)) { _, method, _ ->
            when (method.name) {
                "getCaller" -> caller
                "getCallee" -> callee
                else -> throw UnsupportedOperationException(method.name)
            }
        } as ProxiedCommandSender

    @Test
    fun `a player running the command on themselves issued it`() {
        assertTrue(steve.isIssuedBy(steve))
        assertFalse(staff.isIssuedBy(steve))
    }

    @Test
    fun `execute as the target counts for the caller`() {
        assertFalse(proxied(staff, steve).isIssuedBy(steve))
        assertTrue(proxied(steve, staff).isIssuedBy(steve))
    }
}
