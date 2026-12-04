package dev.slne.surf.core.velocity.player.auth

import dev.slne.surf.core.velocity.player.auth.AuthenticationService.Outcome
import dev.slne.surf.core.velocity.player.auth.DomainAccess.Decision
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AuthenticationTest {
    private val token = ByteArray(32) { it.toByte() }

    @Test
    fun `a matching token verifies`() {
        assertEquals(Outcome.VERIFIED, TransferTokens.verify(token, TransferTokens.hash(token)))
    }

    @Test
    fun `a missing cookie, missing token or wrong token is refused`() {
        assertEquals(Outcome.NO_COOKIE, TransferTokens.verify(null, TransferTokens.hash(token)))
        assertEquals(Outcome.NO_TOKEN, TransferTokens.verify(token, null))
        assertEquals(Outcome.INVALID_TOKEN, TransferTokens.verify(token, TransferTokens.hash(ByteArray(32))))
    }

    @Test
    fun `the team domain is matched regardless of case`() {
        assertEquals(Decision.DENY, decide("TEAM.castcrafter.de", team = false))
        assertEquals(Decision.ALLOW, decide("Team.Castcrafter.DE", team = true))
        assertEquals(Decision.ALLOW, decide("team.castcrafter.de.", team = true))
    }

    @Test
    fun `blocked domains are refused unless bypassed`() {
        assertEquals(Decision.DENY, decide("Blocked.example.org"))
        assertEquals(Decision.ALLOW_WITH_WARNING, decide("blocked.example.org", bypass = true))
        assertEquals(Decision.ALLOW, decide("play.castcrafter.de"))
        assertEquals(Decision.ALLOW, decide(null))
    }

    @Test
    fun `a token is taken from the current store, else from the one of older proxies, and both are cleared`() = runBlocking {
        val current = mutableMapOf<String, String>()
        val legacy = mutableMapOf<String, String>()
        suspend fun take(key: String) = TransferTokens.takeOnce({ current.remove(key) }, { legacy.remove(key) }, { throw it })

        legacy["old"] = "from-old-proxy"
        assertEquals("from-old-proxy", take("old"))
        assertNull(take("old"), "used once")

        current["both"] = "current"
        legacy["both"] = "legacy"
        assertEquals("current", take("both"))
        assertNull(take("both"), "the copy in the legacy store is cleared too")
        assertEquals(emptyMap<String, String>(), legacy)
    }

    @Test
    fun `a failing legacy store does not fail the current one`() = runBlocking {
        val failures = mutableListOf<Exception>()
        assertEquals("current", TransferTokens.takeOnce({ "current" }, { error("legacy down") }, failures::add))
        assertNull(TransferTokens.takeOnce<String>({ null }, { error("legacy down") }, failures::add))
        assertEquals(2, failures.size)
    }

    private fun decide(domain: String?, team: Boolean = false, bypass: Boolean = false) = DomainAccess.decide(
        domain = domain,
        teamDomain = "team.castcrafter.de",
        blockedDomains = listOf("blocked.example.org"),
        hasTeamAccess = { team },
        hasBypass = { bypass },
    )
}
