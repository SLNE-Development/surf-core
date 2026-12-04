package dev.slne.surf.monitoring.privacy

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LogPrivacyTest {

    @Test
    fun `ip addresses are removed, times and versions stay`() {
        assertEquals(
            "Notch[/<ip>:51234] logged in with entity id 42",
            LogPrivacy.redactAddresses("Notch[/203.0.113.7:51234] logged in with entity id 42"),
        )
        assertEquals("from <ip> and <ip>", LogPrivacy.redactAddresses("from 2001:db8::1 and fe80:0:0:0:0:0:0:1"))
        assertEquals("[12:34:56 INFO]: Paper 1.21.4 started", LogPrivacy.redactAddresses("[12:34:56 INFO]: Paper 1.21.4 started"))
        for (text in listOf("a :: b", "Foo::bar", "x::int", "String::class", "use :: here", "::")) {
            assertEquals(text, LogPrivacy.redactAddresses(text))
        }
    }

    @Test
    fun `private commands lose their arguments`() {
        assertEquals("/msg <redacted>", LogPrivacy.commandLine("/msg Notch see you at 10.0.0.1"))
        assertEquals("/essentials:MSG <redacted>", LogPrivacy.commandLine("/essentials:MSG Notch hi"))
        assertEquals("login <redacted>", LogPrivacy.commandLine("login hunter2"))
        assertEquals("/msg", LogPrivacy.commandLine("/msg"))
        assertEquals("/tp Notch 1 2 3", LogPrivacy.commandLine("/tp Notch 1 2 3"))
        assertEquals("/ban x <ip>", LogPrivacy.commandLine("/ban x 198.51.100.2"))
    }

    @Test
    fun `issued command lines are cut`() {
        assertEquals(
            "Notch issued server command: /r <redacted>",
            LogPrivacy.logLine("Notch issued server command: /r secret text"),
        )
        assertEquals(
            "Notch issued server command: /spawn",
            LogPrivacy.logLine("Notch issued server command: /spawn"),
        )
        assertEquals("Command exception: /tell <redacted>", LogPrivacy.logLine("Command exception: /tell Notch hi"))
    }

    @Test
    fun `stack traces are redacted line by line`() {
        val text = "Command exception: /msg Alex meet me at 10.0.0.1\n" +
                "org.bukkit.command.CommandException: Unhandled exception executing 'msg Alex secret' in plugin Msg v1\n" +
                "\tat org.bukkit.command.SimpleCommandMap.dispatch(SimpleCommandMap.java:165)\n" +
                "Caused by: java.net.ConnectException: Connection refused: /203.0.113.7:25565"
        assertEquals(
            "Command exception: /msg <redacted>\n" +
                    "org.bukkit.command.CommandException: Unhandled exception executing 'msg <redacted>' in plugin Msg v1\n" +
                    "\tat org.bukkit.command.SimpleCommandMap.dispatch(SimpleCommandMap.java:165)\n" +
                    "Caused by: java.net.ConnectException: Connection refused: /<ip>:25565",
            LogPrivacy.logLine(text),
        )
        assertEquals(
            "Unhandled exception executing 'spawn <ip>' in plugin Spawn",
            LogPrivacy.logLine("Unhandled exception executing 'spawn 10.0.0.2' in plugin Spawn"),
        )
    }
}
