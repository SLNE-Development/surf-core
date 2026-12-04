package dev.slne.surf.core.core.client.chat.lookup

import dev.slne.surf.api.core.messages.adventure.plain
import dev.slne.surf.core.core.client.chat.command.ChatCommands
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.TestTranslations
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class LookupFilterParsingTest {
    private val keviro = UUID.randomUUID()
    private val ammo = UUID.randomUUID()
    private val known = mapOf("keviro" to keviro, "notammo" to ammo)

    private val resolve: suspend (String) -> UUID? = { known[it.lowercase()] }

    private fun parse(query: Map<String, String>) = runBlocking { query.parseFilters(resolve) }

    @BeforeEach
    fun loadTexts() = TestTranslations.load()

    @Test
    fun `known players are resolved into the filter`() {
        val parsed = parse(mapOf("--sender" to "Keviro", "--receiver" to "NotAmmo", "--deletedBy" to "keviro"))

        val filter = (parsed as ParsedLookupFilters.Valid).filter
        assertEquals(keviro, filter.senderUuid)
        assertEquals(ammo, filter.receiverUuid)
        assertEquals(keviro, filter.deletedBy)
    }

    @Test
    fun `a query without player filters has none`() {
        val filter = (parse(mapOf("--server" to "lobby")) as ParsedLookupFilters.Valid).filter

        assertNull(filter.senderUuid)
        assertNull(filter.receiverUuid)
        assertNull(filter.deletedBy)
    }

    @ParameterizedTest
    @ValueSource(strings = ["--sender", "--receiver", "--deletedBy"])
    fun `an unknown player in any player filter is reported`(key: String) {
        assertEquals(
            ParsedLookupFilters.UnknownPlayer(key, "NichtExistent123"),
            parse(mapOf(key to "NichtExistent123"))
        )
    }

    @Test
    fun `an empty player filter is an unknown player`() {
        assertTrue(parse(mapOf("--sender" to "")) is ParsedLookupFilters.UnknownPlayer)
    }

    @Test
    fun `the lookup fails with the shared message and runs no query for an unknown player`() {
        var queried = false

        val outcome = runBlocking {
            ChatCommands.lookup(mapOf("--sender" to "Keviro", "--receiver" to "NichtExistent123"), "en", resolve) {
                queried = true
                emptyList()
            }
        }

        assertEquals(failure(SurfTranslations.translate("en", "common.command.player-not-found")), outcome)
        assertFalse(queried)
    }

    @Test
    fun `a lookup without results says so in the sender's language`() {
        fun outcome(language: String) = runBlocking {
            ChatCommands.lookup(mapOf("--sender" to "Keviro"), language, resolve) { emptyList() }
        }

        assertEquals("Es wurden keine Ergebnisse gefunden.", (outcome("de") as CommandOutcome.Reply).message.plain().substringAfter("| "))
        assertEquals("No results were found.", (outcome("en") as CommandOutcome.Reply).message.plain().substringAfter("| "))
    }

    @Test
    fun `a lookup name resolves to the network uuid before the mojang uuid`() {
        val networkUuid = UUID.randomUUID()
        val mojangUuid = UUID.randomUUID()

        val resolved = runBlocking {
            ChatCommands.resolveLookupPlayer("DevPlayer1", { networkUuid }, { mojangUuid })
        }

        assertEquals(networkUuid, resolved)
    }

    @Test
    fun `a name the network has never seen falls back to mojang`() {
        val mojangUuid = UUID.randomUUID()

        assertEquals(mojangUuid, runBlocking { ChatCommands.resolveLookupPlayer("Notch", { null }, { mojangUuid }) })
        assertNull(runBlocking { ChatCommands.resolveLookupPlayer("Nobody", { null }, { null }) })
    }

    @Test
    fun `sender, receiver and limit end up in the filter`() {
        val filter = (parse(ChatCommands.parseLookupQuery("--sender Keviro --receiver NotAmmo --limit 3"))
                as ParsedLookupFilters.Valid).filter

        assertEquals(keviro, filter.senderUuid)
        assertEquals(ammo, filter.receiverUuid)
        assertEquals(3, filter.limit)
    }

    @Test
    fun `the lookup queries with the resolved filter`() {
        var queriedSender: UUID? = null

        runBlocking {
            ChatCommands.lookup(mapOf("--sender" to "Keviro"), "de", resolve) {
                queriedSender = it.senderUuid
                emptyList()
            }
        }

        assertEquals(keviro, queriedSender)
    }

    @ParameterizedTest
    @ValueSource(strings = ["--messageUuid=abc", "--range=gestern", "--deleted=ja", "--limit=viele", "--limit=-5", "--type="])
    fun `a value that cannot be parsed is reported instead of dropping the filter`(pair: String) {
        val (key, value) = pair.split('=', limit = 2)

        assertEquals(ParsedLookupFilters.Invalid(key, value), parse(mapOf(key to value)))
    }

    @Test
    fun `valid values of the other filters are parsed`() {
        val uuid = UUID.randomUUID()
        val filter = (parse(mapOf("--messageUuid" to uuid.toString(), "--range" to "1d", "--deleted" to "TRUE"))
                as ParsedLookupFilters.Valid).filter

        assertEquals(uuid, filter.messageUuid)
        assertTrue(filter.after != null)
        assertEquals(true, filter.deleted)
    }

    @Test
    fun `the limit is capped`() {
        val filter = (parse(mapOf("--limit" to "100000000")) as ParsedLookupFilters.Valid).filter

        assertEquals(dev.slne.surf.core.api.chat.entry.HistoryFilter.MAX_LIMIT, filter.limit)
    }

    @Test
    fun `the lookup fails with the invalid filter and runs no query`() {
        var queried = false

        val outcome = runBlocking {
            ChatCommands.lookup(mapOf("--messageUuid" to "abc"), "de", resolve) {
                queried = true
                emptyList()
            }
        }

        assertTrue(outcome is CommandOutcome.Failure)
        assertFalse(queried)
    }
}
