package dev.slne.surf.core.core.common.config

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class ConfigTreeTest {
    private val defaults = ConfigTree.parse(
        """{"header":"H","footer":"F","interval":5,"formats":{"default":"d","team":"t"}}"""
    ).jsonObject
    private val identity = ConfigIdentity("lobby01", "lobby")

    private fun entry(scope: String, key: String, value: String) = ConfigEntry("tab", scope, key, value, 1, "admin")

    @Test
    fun `scopes parse and print`() {
        assertEquals(ConfigScope.Global, ConfigScope.parse("global"))
        assertEquals(ConfigScope.Category("lobby"), ConfigScope.parse("category:lobby"))
        assertEquals(ConfigScope.Server("lobby01"), ConfigScope.parse("server:lobby01"))
        assertNull(ConfigScope.parse("server:"))
        assertNull(ConfigScope.parse("world:x"))
        assertTrue(identity.applies("category:lobby"))
        assertFalse(identity.applies("server:lobby02"))
    }

    @Test
    fun `paths read and write nested values`() {
        assertEquals(JsonPrimitive("t"), ConfigTree.get(defaults, "formats.team"))
        assertNull(ConfigTree.get(defaults, "formats.missing.deeper"))
        val changed = ConfigTree.with(defaults, "formats.vip", JsonPrimitive("v"))
        assertEquals(JsonPrimitive("v"), ConfigTree.get(changed, "formats.vip"))
        assertEquals(JsonPrimitive("d"), ConfigTree.get(changed, "formats.default"))
        assertThrows<IllegalArgumentException> { ConfigTree.segments("a..b") }
    }

    @Test
    fun `most specific scope wins`() {
        val resolved = ConfigTree.resolve(
            "tab", defaults, listOf(
                entry("server:lobby01", "header", "\"server\""),
                entry("global", "header", "\"global\""),
                entry("category:lobby", "header", "\"category\""),
                entry("category:lobby", "footer", "\"category footer\""),
                entry("server:other", "footer", "\"other\""),
                entry("global", "interval", "10"),
            ), identity.scopes
        )
        assertEquals(JsonPrimitive("server"), resolved["header"])
        assertEquals(JsonPrimitive("category footer"), resolved["footer"])
        assertEquals(JsonPrimitive(10), resolved["interval"])
    }

    @Test
    fun `stored objects keep defaults added later and deeper paths override`() {
        val resolved = ConfigTree.resolve(
            "tab", defaults, listOf(
                entry("global", "formats", """{"default":"stored"}"""),
                entry("global", "formats.team", "\"deep\""),
            ), identity.scopes
        )
        val formats = resolved["formats"] as JsonObject
        assertEquals(JsonPrimitive("stored"), formats["default"])
        assertEquals(JsonPrimitive("deep"), formats["team"])
    }

    @Test
    fun `invalid entries are skipped and reported`() {
        val invalid = mutableListOf<ConfigEntry>()
        val resolved = ConfigTree.resolve(
            "tab", defaults, listOf(entry("global", "header", "not json")), identity.scopes
        ) { e, _ -> invalid += e }
        assertEquals(JsonPrimitive("H"), resolved["header"])
        assertEquals(1, invalid.size)
    }

    @Test
    fun `other features are ignored`() {
        val resolved = ConfigTree.resolve(
            "tab", defaults, listOf(ConfigEntry("chat", "global", "header", "\"x\"")), identity.scopes
        )
        assertEquals(defaults, resolved)
    }

    @Test
    fun `seeded defaults are shown but not applied, edited and scoped entries are`() {
        val seeded = ConfigEntry("tab", "global", "header", "\"other version's default\"")
        assertTrue(seeded.isSeededDefault)
        assertEquals(defaults, ConfigTree.resolve("tab", defaults, listOf(seeded), identity.scopes))

        val edited = seeded.copy(value = "\"edited\"", updatedBy = "admin")
        assertFalse(edited.isSeededDefault)
        assertEquals(JsonPrimitive("edited"), ConfigTree.resolve("tab", defaults, listOf(edited), identity.scopes)["header"])

        // Only the global scope is seeded; a default-authored entry elsewhere is a real value.
        val scoped = seeded.copy(scope = "server:lobby01", value = "\"server\"")
        assertFalse(scoped.isSeededDefault)
        assertEquals(JsonPrimitive("server"), ConfigTree.resolve("tab", defaults, listOf(scoped), identity.scopes)["header"])
    }

    @Test
    fun `seeded defaults of a feature build a tree without the edited or scoped entries`() {
        val seeded = ConfigTree.seededDefaults(
            "tab", listOf(
                ConfigEntry("tab", "global", "header", "\"H\""),
                ConfigEntry("tab", "global", "formats", """{"default":"d"}"""),
                ConfigEntry("tab", "global", "footer", "\"edited\"", 1, "admin"),
                ConfigEntry("tab", "server:lobby01", "interval", "7"),
                ConfigEntry("tab", "global", "broken", "not json"),
                ConfigEntry("chat", "global", "prefix", "\"p\""),
            )
        )
        assertEquals(ConfigTree.parse("""{"header":"H","formats":{"default":"d"}}"""), seeded)
    }
}
