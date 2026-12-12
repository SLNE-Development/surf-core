package dev.slne.surf.core.core.client.settings.service

import dev.slne.surf.core.api.settings.setting.PlayerSetting
import dev.slne.surf.core.api.settings.setting.Setting
import dev.slne.surf.core.api.settings.setting.SettingKeys
import java.util.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class SettingsServiceTest {
    /** The microservice and Redis: fails while [down], records every call. */
    private class FakeBackend : SettingsBackend {
        var down = false
        var failLoads = 0
        val stored = mutableMapOf<UUID, MutableMap<String, String>>()
        val saveCalls = mutableListOf<Map<String, String>>()
        val created = mutableListOf<Map<String, String>>()
        val published = mutableListOf<Set<String>>()

        /** Every setting stored in the database. */
        val settings = linkedMapOf<String, Setting>()

        /** While set, [findAllSettings] reads the settings and then waits for it before returning. */
        var findAllGate: CompletableDeferred<Unit>? = null

        override suspend fun findAllSettings(): List<Setting> {
            val snapshot = settings.values.toList()
            findAllGate?.await()
            return snapshot
        }

        override suspend fun findPlayerSettings(playerUuid: UUID): Map<String, String> {
            if (failLoads > 0) {
                failLoads--
                error("microservice down")
            }
            check(!down) { "microservice down" }
            return stored[playerUuid].orEmpty().toMap()
        }

        override suspend fun savePlayerSettings(playerUuid: UUID, values: Map<String, String>) {
            check(!down) { "microservice down" }
            saveCalls += values
            stored.getOrPut(playerUuid) { mutableMapOf() }.putAll(values)
        }

        override suspend fun createSettings(defaultValues: Map<String, String>): List<Setting> {
            created += defaultValues
            return defaultValues.map { (name, default) -> Setting(name, default).also { settings[name] = it } }
        }

        override suspend fun publishSaved(playerUuid: UUID, values: Map<String, String>) {}

        override suspend fun publishRegistered(names: Set<String>) {
            published += names
        }
    }

    private val backend = FakeBackend()
    private val player = UUID.randomUUID()
    private val prefix = "test-${UUID.randomUUID()}"
    private val pings = "$prefix:pings"
    private val sounds = "$prefix:sounds"

    @BeforeEach
    fun setUp() = runBlocking {
        SettingsService.backend = backend
        SettingsService.createSettings(mapOf(pings to "true", sounds to "true"))
        Unit
    }

    @AfterEach
    fun tearDown() {
        SettingsService.invalidatePlayerSettingsCache(player)
        SettingsService.backend = SettingsBackend.Remote
    }

    private fun setting(name: String) = checkNotNull(SettingsService.getSettingByName(name))

    @Test
    fun `a value is cached only once it is stored`() = runBlocking {
        SettingsService.cachePlayerSettings(player)
        backend.down = true

        assertThrows<IllegalStateException> {
            runBlocking { SettingsService.savePlayerSetting(player, PlayerSetting(setting(pings), "false")) }
        }

        assertEquals("true", SettingsService.getSettingValueOrDefault(player, pings))
    }

    @Test
    fun `load listeners see the loaded values before the change listeners and invalidation is announced`() = runBlocking {
        backend.stored[player] = mutableMapOf(pings to "false")
        val calls = mutableListOf<String>()
        SettingsService.onPlayerSettingsLoaded { uuid ->
            if (uuid == player) calls += "loaded:" + SettingsService.getSettingValueOrDefault(player, pings)
        }
        SettingsService.onPlayerSettingsChanged { uuid, names ->
            if (uuid == player) calls += "changed:" + names.joinToString()
        }
        SettingsService.onPlayerSettingsInvalidated { uuid ->
            if (uuid == player) calls += "invalidated"
        }

        SettingsService.cachePlayerSettings(player)
        SettingsService.invalidatePlayerSettingsCache(player)

        assertEquals(listOf("loaded:false", "changed:$pings", "invalidated"), calls)
    }

    @Test
    fun `the values of the menu are stored with one call`() = runBlocking {
        SettingsService.cachePlayerSettings(player)

        SettingsService.savePlayerSettings(
            player,
            listOf(PlayerSetting(setting(pings), "false"), PlayerSetting(setting(sounds), "false"))
        )

        assertEquals(listOf(mapOf(pings to "false", sounds to "false")), backend.saveCalls)
        assertEquals("false", SettingsService.getSettingValueOrDefault(player, pings))
        assertEquals("false", SettingsService.getSettingValueOrDefault(player, sounds))
    }

    @Test
    @Suppress("DEPRECATION")
    fun `the friend highlight style is stored together with the legacy boolean`() = runBlocking {
        val style = SettingKeys.FRIEND_HIGHLIGHT_STYLE.name
        val bold = SettingKeys.FRIEND_HIGHLIGHT_BOLD.name
        SettingsService.createSettings(mapOf(style to "BOLD", bold to "true"))
        SettingsService.cachePlayerSettings(player)

        SettingsService.savePlayerSetting(player, PlayerSetting(setting(style), "NONE"))

        assertEquals(listOf(mapOf(style to "NONE", bold to "false")), backend.saveCalls)
        assertEquals("false", SettingsService.getSettingValueOrDefault(player, bold))

        SettingsService.savePlayerSetting(player, PlayerSetting(setting(bold), "true"))

        assertEquals(mapOf(bold to "true", style to "BOLD"), backend.saveCalls.last())
        assertEquals("BOLD", SettingsService.getSettingValueOrDefault(player, style))
    }

    @Test
    fun `a joining player's values are loaded again after a failure`() = runBlocking {
        backend.stored[player] = mutableMapOf(pings to "false")
        backend.failLoads = 1

        assertTrue(SettingsService.cacheJoinedPlayerSettings(player) { true })
        assertEquals("false", SettingsService.getSettingValueOrDefault(player, pings))
    }

    @Test
    fun `the join load stops once the player left`() = runBlocking {
        backend.down = true
        var online = true

        val loaded = SettingsService.cacheJoinedPlayerSettings(player) {
            online.also { online = false }
        }

        assertFalse(loaded)
        assertFalse(SettingsService.isCached(player))
    }

    @Test
    fun `an older join load does not drop the values of a newer session`() = runBlocking {
        backend.stored[player] = mutableMapOf(pings to "false")
        backend.failLoads = 1
        var firstSessionOnline = true

        // first session: its load fails and waits for the retry
        val firstLoad = launch { SettingsService.cacheJoinedPlayerSettings(player) { firstSessionOnline } }
        yield()

        // the player left and joined again; the new session loads at once
        firstSessionOnline = false
        assertTrue(SettingsService.cacheJoinedPlayerSettings(player) { true })

        firstLoad.join()

        assertTrue(SettingsService.isCached(player))
        assertEquals("false", SettingsService.getSettingValueOrDefault(player, pings))
    }

    @Test
    fun `only new or changed defaults are sent and announced`() = runBlocking {
        backend.created.clear()
        backend.published.clear()

        SettingsService.createSettings(mapOf(pings to "true"))
        assertTrue(backend.created.isEmpty())
        assertTrue(backend.published.isEmpty())

        SettingsService.createSettings(mapOf(pings to "false"))
        assertEquals(listOf(mapOf(pings to "false")), backend.created)
        assertEquals(listOf(setOf(pings)), backend.published)
        assertEquals("false", setting(pings).defaultValue)
    }

    @Test
    fun `a refresh that read before a registration does not drop the registered setting`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        backend.findAllGate = gate
        val news = "$prefix:news"

        // a refresh (another server announced settings) reads the database and waits for its answer
        val refresh = launch { SettingsService.refreshSettings() }
        yield()

        // meanwhile a plugin registers a new setting
        val creation = async { SettingsService.createSetting(news, "true") }
        yield()

        gate.complete(Unit)
        refresh.join()

        assertEquals(Setting(news, "true"), creation.await())
        assertEquals("true", setting(news).defaultValue)
        backend.findAllGate = null
    }

    @Test
    fun `an uncached player has no loaded value`() {
        assertFalse(SettingsService.isCached(player))
        assertNull(SettingsService.getSettingForPlayer(player, pings))
    }
}
