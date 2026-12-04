package dev.slne.surf.core.core.client.join

import dev.slne.surf.core.api.join.JoinDenial
import dev.slne.surf.core.core.client.i18n.TestTranslations
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.kyori.adventure.text.Component
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ProxyCheckAnswererTest {
    @BeforeEach
    fun loadTranslations() = TestTranslations.load()

    private val time = TestTimeSource()
    private val reservations = ArrivalReservations(10.seconds)
    private var online = 0
    private var max = 0

    private val gate = MaxPlayersRequirement({ online }, { max }, reservations::pending)
    private val answerer = ProxyCheckAnswerer(reservations, { gate }, deadline = 7.seconds, timeSource = time)

    private fun attempt(vararg permissions: String) = object : LocalizedJoinAttempt {
        override val uuid: UUID = UUID.randomUUID()
        override val name = "Tester"
        override val server = "survival01"
        override val language = "de"
        override suspend fun hasPermission(permission: String) = permission in permissions
    }

    @Test
    fun `slow checks of different players run at the same time`() = runBlocking {
        val bothStarted = CompletableDeferred<Unit>()
        var started = 0
        val check: suspend (dev.slne.surf.core.api.join.JoinAttempt) -> JoinDenial? = {
            if (++started == 2) bothStarted.complete(Unit)
            // Each check waits for the other one to have started: with one check at a time this
            // never finishes.
            bothStarted.await()
            null
        }

        withTimeout(5.seconds) {
            listOf(attempt(), attempt()).map { async { answerer.answer(it, check) } }.awaitAll()
        }
        assertEquals(2, reservations.pending())
    }

    @Test
    fun `concurrent checks for the last place reserve it once`() = runBlocking {
        online = 9
        max = 10
        val release = CompletableDeferred<Unit>()
        var started = 0
        val check: suspend (dev.slne.surf.core.api.join.JoinAttempt) -> JoinDenial? = {
            // All pass max-players inside the check (nobody has reserved yet), then finish together.
            assertNull(gate.check(it))
            if (++started == 5) release.complete(Unit)
            release.await()
            null
        }

        val answers = withTimeout(5.seconds) {
            List(5) { attempt() }.map { async { answerer.answer(it, check) } }.awaitAll()
        }

        assertEquals(1, answers.count { it == null })
        assertTrue(answers.filterNotNull().all { it.requirementId == MaxPlayersRequirement.ID })
        assertEquals(1, reservations.pending())
    }

    @Test
    fun `a check that outlasts the proxy's timeout reserves nothing`() = runBlocking {
        val player = attempt()
        val denial = answerer.answer(player) {
            time += 8.seconds
            null
        }

        assertNull(denial)
        assertEquals(0, reservations.pending())
        assertTrue(!reservations.consume(player.uuid), "the arrival is checked again")
    }

    @Test
    fun `bypass takes a place on a full server`() = runBlocking {
        online = 10
        max = 10
        val bypass = attempt(CorePermissions.Player.BYPASS_MAX_PLAYERS)

        assertNull(answerer.answer(bypass) { null })
        assertTrue(reservations.consume(bypass.uuid))

        val other = answerer.answer(attempt()) { null }
        assertEquals(MaxPlayersRequirement.ID, other?.requirementId)
    }

    @Test
    fun `a refusal of a requirement is passed on and reserves nothing`() = runBlocking {
        val denial = JoinDenial("whitelist", Component.text("no"))
        assertSame(denial, answerer.answer(attempt()) { denial })
        assertEquals(0, reservations.pending())
    }

    @Test
    fun `without a max-players gate every allowed player reserves`() = runBlocking {
        val noGate = ProxyCheckAnswerer(reservations, { null }, deadline = 7.seconds, timeSource = time)
        assertNull(noGate.answer(attempt()) { null })
        assertNull(noGate.answer(attempt()) { null })
        assertEquals(2, reservations.pending())
    }

    @Test
    fun `a repeated check of the same player replaces the reservation`() = runBlocking {
        online = 9
        max = 10
        val player = attempt()
        assertNull(answerer.answer(player) { null })
        assertNull(answerer.answer(player) { null }, "the player's own reservation does not count")
        assertEquals(1, reservations.pending())
    }
}
