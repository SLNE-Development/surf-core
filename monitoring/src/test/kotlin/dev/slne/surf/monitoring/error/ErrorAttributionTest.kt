package dev.slne.surf.monitoring.error

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ErrorAttributionTest {
    private val owners = mapOf(
        "com.example.dummy." to "dummy",
        "dev.slne.surf.api." to "surf-api",
        "dev.slne.surf.core." to "surf-core-paper",
    )

    private fun ownerOf(className: String): String? =
        owners.entries.firstOrNull { className.startsWith(it.key) }?.value

    private fun frame(type: String, method: String = "run", line: Int = 10) =
        StackTraceElement(type, method, "X.kt", line)

    private fun throwable(vararg frames: StackTraceElement, cause: Throwable? = null): Throwable =
        IllegalStateException("boom", cause).apply { stackTrace = arrayOf(*frames) }

    @Test
    fun `the first plugin frame in throw order is the causing plugin`() {
        val error = throwable(
            frame("java.util.HashMap", "get"),
            frame("com.example.dummy.DummyListener", "onJoin"),
            frame("org.bukkit.plugin.java.JavaPluginLoader", "execute"),
            frame("dev.slne.surf.core.paper.chat.ChatListener", "onEvent"),
            frame("net.minecraft.server.MinecraftServer", "tick"),
        )

        val featureOf = { name: String -> if (name.endsWith(".chat.ChatListener")) "chat" else null }
        val attribution = ErrorAttribution.resolve(error, ::ownerOf, featureOf = featureOf)

        assertEquals("dummy", attribution.plugin)
        assertEquals("surf-core-paper", attribution.entrypointPlugin)
        assertEquals("chat", attribution.feature)
    }

    @Test
    fun `framework plugins are skipped while another plugin is on the stack`() {
        val error = throwable(
            frame("dev.slne.surf.api.paper.command.Executor", "execute"),
            frame("com.example.dummy.DummyCommand", "run"),
        )

        assertEquals("dummy", ErrorAttribution.resolve(error, ::ownerOf, ErrorAttribution::isFrameworkPlugin).plugin)
        assertEquals("surf-api", ErrorAttribution.resolve(error, ::ownerOf).plugin)
    }

    @Test
    fun `surf-api is a framework plugin under its name on every platform`() {
        for (name in listOf("surf-api", "surf-paper-api", "surf-api-velocity")) {
            assertEquals(true, ErrorAttribution.isFrameworkPlugin(name), name)
        }
        assertEquals(false, ErrorAttribution.isFrameworkPlugin("surf-core-paper"))
    }

    @Test
    fun `a framework plugin is blamed when it is the only plugin on the stack`() {
        val error = throwable(frame("dev.slne.surf.api.Foo"), frame("java.lang.Thread"))

        assertEquals("surf-api", ErrorAttribution.resolve(error, ::ownerOf, ErrorAttribution::isFrameworkPlugin).plugin)
    }

    @Test
    fun `the deepest cause decides, not the server's wrapper`() {
        val cause = throwable(frame("com.example.dummy.DummyListener", "onJoin"))
        val wrapper = RuntimeException("Could not pass event", cause).apply {
            stackTrace = arrayOf(frame("dev.slne.surf.core.paper.Wrapper"), frame("org.bukkit.Server"))
        }

        val attribution = ErrorAttribution.resolve(wrapper, ::ownerOf)

        assertEquals("dummy", attribution.plugin)
        assertEquals(IllegalStateException::class.java.name, attribution.fingerprint.first())
    }

    @Test
    fun `no plugin on the stack leaves the plugin open`() {
        val error = throwable(frame("net.minecraft.server.Level"), frame("java.lang.Thread"))

        assertNull(ErrorAttribution.resolve(error, ::ownerOf).plugin)
    }

    @Test
    fun `the fingerprint ignores line numbers and compiler counters`() {
        val first = throwable(
            frame("com.example.dummy.Task\$run\$1", "invokeSuspend", 10),
            frame("com.example.dummy.Task\$\$Lambda/0x000001", "accept", 11),
            frame("com.example.dummy.Task", "lambda\$start\$3", 12),
        )
        val second = throwable(
            frame("com.example.dummy.Task\$run\$2", "invokeSuspend", 99),
            frame("com.example.dummy.Task\$\$Lambda/0x0000ff", "accept", 98),
            frame("com.example.dummy.Task", "lambda\$start\$7", 97),
        )

        val fingerprint = ErrorAttribution.resolve(first, ::ownerOf).fingerprint
        assertEquals(fingerprint, ErrorAttribution.resolve(second, ::ownerOf).fingerprint)
        assertEquals(
            listOf(
                IllegalStateException::class.java.name,
                "com.example.dummy.Task\$run\$.invokeSuspend",
                "com.example.dummy.Task\$\$Lambda.accept",
                "com.example.dummy.Task.lambda\$start",
            ),
            fingerprint,
        )
    }

    @Test
    fun `the fingerprint is the causing code without the server frames in between`() {
        val error = throwable(
            frame("java.util.Objects", "requireNonNull"),
            frame("com.example.dummy.A", "a"),
            frame("org.bukkit.plugin.RegisteredListener", "callEvent"),
            frame("io.papermc.paper.plugin.manager.PaperEventManager", "callEvent"),
            frame("com.example.dummy.B", "b"),
        )

        assertEquals(
            listOf(IllegalStateException::class.java.name, "com.example.dummy.A.a", "com.example.dummy.B.b"),
            ErrorAttribution.resolve(error, ::ownerOf).fingerprint,
        )
    }

    @Test
    fun `a lookup that throws does not lose the attribution of other frames`() {
        val error = throwable(frame("com.broken.Thing"), frame("com.example.dummy.A"))
        val attribution = ErrorAttribution.resolve(error, { name ->
            if (name.startsWith("com.broken")) error("broken loader") else ownerOf(name)
        })

        assertEquals("dummy", attribution.plugin)
    }

    @Test
    fun `a cause cycle does not loop`() {
        val a = RuntimeException("a")
        val b = RuntimeException("b", a)
        a.initCause(b)

        assertEquals(2, ErrorAttribution.chainOf(b).size)
    }
}
