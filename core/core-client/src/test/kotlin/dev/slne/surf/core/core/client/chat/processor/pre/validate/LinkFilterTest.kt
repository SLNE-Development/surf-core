package dev.slne.surf.core.core.client.chat.processor.pre.validate

import dev.slne.surf.core.core.client.chat.util.ChatLinks
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.assertTimeoutPreemptively
import java.time.Duration
import org.junit.jupiter.api.Test

/**
 * The link filter and the link detection it shares with the clickable links, with the cases of
 * the chat audit (CHAT-03, CHAT-21).
 */
class LinkFilterTest {
    private val defaults = listOf(
        "castcrafter.de",
        "twitch.tv/castcrafter",
        "youtube.com/castcrafter",
        "discord.gg/castcrafter",
    )

    private fun blocked(message: String) = findDisallowedLink(message, defaults)

    @Test
    fun `links the URI parser rejected are blocked`() {
        assertEquals("evil.com/a|b", blocked("schau evil.com/a|b"))
        assertEquals("discord.gg/abc`", blocked("discord.gg/abc`"))
        assertEquals("evil_site.com", blocked("evil_site.com"))
    }

    @Test
    fun `a suffix of an allowed domain is not allowed`() {
        assertEquals("evilcastcrafter.de", blocked("evilcastcrafter.de"))
        assertEquals("castcrafter.de.evil.com", blocked("castcrafter.de.evil.com"))
        assertEquals("https://castcrafter.de@evil.com", blocked("https://castcrafter.de@evil.com"))
        assertEquals("https://evil.com\\@castcrafter.de", blocked("https://evil.com\\@castcrafter.de"))
    }

    @Test
    fun `links that are no valid URL are not clickable`() {
        assertNull(ChatLinks.parse("castcrafter.de/a|b").url)
        assertNull(ChatLinks.parse("https://castcrafter.de/a`b").url)
    }

    @Test
    fun `allowed hosts and their subdomains pass`() {
        assertNull(blocked("castcrafter.de"))
        assertNull(blocked("https://www.castcrafter.de/shop?x=1"))
        assertNull(blocked("shop.castcrafter.de"))
    }

    @Test
    fun `allowed entries with a path pass, other paths of that host do not`() {
        assertNull(blocked("twitch.tv/castcrafter"))
        assertNull(blocked("https://www.twitch.tv/castcrafter/videos"))
        assertNull(blocked("youtube.com/castcrafter"))
        assertNull(blocked("discord.gg/castcrafter"))
        assertNull(blocked("discord.gg/CastCrafter"))

        assertEquals("twitch.tv/castcrafterx", blocked("twitch.tv/castcrafterx"))
        assertEquals("discord.gg/abc", blocked("discord.gg/abc"))
        assertEquals("twitch.tv", blocked("twitch.tv"))
    }

    @Test
    fun `links on rarely used top level domains are blocked`() {
        assertEquals("free-robux.sbs", blocked("free-robux.sbs"))
        assertEquals("nitro.party/claim", blocked("hol dir nitro.party/claim"))
        assertEquals("evil.quest", blocked("evil.quest"))
        assertEquals("xn--80ak6aa92e.com", blocked("xn--80ak6aa92e.com"))
    }

    @Test
    fun `labels after an allowed host are part of the host`() {
        assertEquals("castcrafter.de.evil.party", blocked("castcrafter.de.evil.party"))
        // Not even a top level domain: the host is still not the allowed castcrafter.de.
        assertEquals("castcrafter.de.evil.zzqq", blocked("castcrafter.de.evil.zzqq"))
        assertEquals("shop.castcrafter.de.evil.zzqq/x", blocked("shop.castcrafter.de.evil.zzqq/x"))
    }

    @Test
    fun `the top level domain list is loaded`() {
        for (tld in listOf("com", "de", "sbs", "party", "quest", "uk", "xn--p1ai", "web", "server", "gaming")) {
            assertTrue(tld in ChatLinks.topLevelDomains, tld)
        }
        assertFalse("danke" in ChatLinks.topLevelDomains)
    }

    @Test
    fun `every top level domain makes a link`() {
        for (tld in ChatLinks.topLevelDomains) {
            assertEquals(listOf("x.$tld"), ChatLinks.find("schau x.$tld, ok").map { it.host }.toList(), tld)
            assertEquals(listOf("x.${tld}x.de"), ChatLinks.find("x.${tld}x.de").map { it.host }.toList(), tld)
        }
    }

    @Test
    fun `long dotted messages are scanned quickly`() {
        val message = "a.b-c.".repeat(43).take(256)

        assertTimeoutPreemptively(Duration.ofSeconds(5)) {
            repeat(1_000) { ChatLinks.find(message).toList() }
        }
    }

    @Test
    fun `dot segments do not lead out of an allowed path`() {
        for (link in listOf(
            "discord.gg/castcrafter/../scaminvite",
            "discord.gg/castcrafter/%2e%2e/scaminvite",
            "discord.gg/castcrafter/.%2E/scaminvite",
            "https://twitch.tv/castcrafter/../x",
            "twitch.tv/castcrafter/./../other",
            "discord.gg/castcrafter\\..\\scaminvite",
            "discord.gg/castcrafter%2f..%2fscaminvite",
        )) {
            assertEquals(link, blocked(link), link)
        }

        assertNull(blocked("twitch.tv/castcrafter/videos?x=../y"))
        assertNull(blocked("twitch.tv/castcrafter/videos#../y"))
        assertNull(blocked("twitch.tv/castcrafter/v1.2/clip..x"))
    }

    @Test
    fun `sentence punctuation after a link is not part of it`() {
        assertNull(blocked("Schau mal auf https://castcrafter.de, da gibts mehr"))
        assertNull(blocked("(https://castcrafter.de)"))
        assertNull(blocked("https://castcrafter.de!"))
        assertNull(blocked("auf twitch.tv/castcrafter, live"))
        assertNull(blocked("(discord.gg/castcrafter)"))
        assertNull(blocked("\"https://www.castcrafter.de/shop?x=1\";"))

        assertEquals(listOf("https://castcrafter.de"), ChatLinks.find("(https://castcrafter.de),").map { it.text }.toList())
        assertEquals("https://castcrafter.de", ChatLinks.parse("https://castcrafter.de").url)
    }

    @Test
    fun `a host with characters no host has is blocked and not clickable`() {
        assertEquals("https://castcrafter.de,evil.com", blocked("https://castcrafter.de,evil.com"))
        assertNull(ChatLinks.parse("https://castcrafter.de,evil.com").url)
    }

    @Test
    fun `normal sentences are no links`() {
        assertNull(blocked("ok.danke"))
        assertNull(blocked("Hallo.Wie gehts"))
        assertNull(blocked("ich spiele 1.21.4"))
        assertNull(blocked("z.B. das hier"))
        assertNull(blocked("das kostet 1.5 Euro"))
    }

    @Test
    fun `ip addresses and hidden links are blocked`() {
        assertEquals("1.2.3.4:25565", blocked("join 1.2.3.4:25565"))
        assertEquals("evil.com", blocked("..evil.com"))
        assertEquals("www.evil", blocked("www.evil"))
        assertEquals("ftp://evil", blocked("ftp://evil"))
    }

    @Test
    fun `only links that open in a browser get a url`() {
        assertEquals("https://castcrafter.de", ChatLinks.parse("castcrafter.de").url)
        assertEquals("http://castcrafter.de/a", ChatLinks.parse("http://castcrafter.de/a").url)
        assertNull(ChatLinks.parse("1.2.3.4:25565").url)
        assertNull(ChatLinks.parse("ftp://evil").url)
    }

    @Test
    fun `versions and abbreviations are not detected as links`() {
        assertEquals(emptyList<String>(), ChatLinks.find("1.21.4 z.B ok.danke 1.5").map { it.text }.toList())
        assertEquals(listOf("castcrafter.de", "castcrafter.de"), ChatLinks.find("castcrafter.de und castcrafter.de").map { it.text }.toList())
    }
}
