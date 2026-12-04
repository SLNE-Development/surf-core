package dev.slne.surf.core.core.client.chat.util

import java.net.URI
import java.util.Locale

/**
 * A link found in a chat message.
 *
 * @property text the link as it was typed
 * @property host the lowercase host without a leading `www.` and without port; empty if the link
 * has no usable host, which the link filter treats as disallowed
 * @property path everything after the host and port (`/a/b?c#d`), empty if there is none
 * @property url where clicking the link leads: the link itself for `http(s)://` links,
 * `https://` + the link for links without a scheme, `null` for links that are not opened in a
 * browser (IP addresses, other schemes)
 */
data class ChatLink(val text: String, val host: String, val path: String, val url: String?)

/**
 * The one link detection of the chat, shared by the link filter ([findDisallowedLink]) and the
 * clickable links of the rendered messages ([updateLinks]), so a link the filter does not see is
 * never made clickable and vice versa.
 *
 * A link is
 * - anything with a scheme (`https://…`, `ftp://…`),
 * - anything starting with `www.`,
 * - an IPv4 address, optionally with port (`1.2.3.4:25565`),
 * - or a host whose last label is a known top level domain ([topLevelDomains]).
 *
 * Plain `word.word` text without a known top level domain ("ok.danke", "1.21.4", "z.B") is no
 * link.
 */
object ChatLinks {
    private val schemeRegex = Regex("^[a-z][a-z0-9+.\\-]*://", RegexOption.IGNORE_CASE)

    /**
     * Generic top level domains that are common in links (and spam). Country code top level
     * domains are taken from the ISO 3166 country codes, see [topLevelDomains].
     */
    private val genericTopLevelDomains = setOf(
        "com", "net", "org", "info", "biz", "name", "pro", "edu", "gov", "mil", "int", "mobi", "asia",
        "tel", "travel", "jobs", "xyz", "top", "online", "site", "website", "web", "space", "store",
        "shop", "club", "live", "link", "click", "app", "dev", "page", "cloud", "host", "hosting",
        "server", "network", "games", "game", "gaming", "fun", "icu", "buzz", "vip", "work", "world",
        "today", "blog", "news", "tech", "art", "wiki", "stream", "chat", "social", "media", "lol",
        "wtf", "ninja", "rocks", "codes", "email", "money", "cash", "bet", "casino", "win", "bid",
        "loan", "download", "zip", "mov", "one", "ltd", "group", "company", "digital", "studio",
        "design", "agency", "services", "solutions", "systems", "support", "team", "center",
        "community", "events", "family", "global", "guru", "house", "land", "life", "love", "market",
        "moe", "plus", "run", "school", "show", "software", "style", "tips", "tools", "town", "video",
        "zone", "onion", "xxx", "porn", "sex", "adult", "gift", "gifts", "free", "deals", "sale",
        // Country codes that are not ISO 3166 codes but are in use.
        "uk", "eu", "ac", "su",
    )

    /** Every top level domain that makes `name.tld` a link. */
    val topLevelDomains: Set<String> =
        genericTopLevelDomains + Locale.getISOCountries().map { it.lowercase(Locale.ROOT) }

    /**
     * The last character of a link: no sentence punctuation and no closing bracket or quote, so in
     * "schau castcrafter.de/shop, cool" or "(https://castcrafter.de)" the punctuation is not part
     * of the link.
     */
    private const val LAST = "[^\\s.,;:!?)\\]}>'\"]"
    private const val PATH = "(?:[/?#](?:\\S*$LAST)?)?"
    private const val PORT = "(?::\\d{1,5})?"

    /** What a host may consist of; a host with any other character is no usable host. */
    private val hostRegex = Regex("[a-z0-9._\\-]+")

    /** Matches every link of a message; see [ChatLinks] for what counts as a link. */
    val regex: Regex = Regex(
        listOf(
            // With scheme: everything up to the next whitespace, without trailing punctuation.
            "\\b[a-z][a-z0-9+.\\-]*://\\S*$LAST",
            // www.
            "(?<![\\w\\-])www\\.[\\w\\-]+(?:\\.[\\w\\-]+)*$PORT$PATH",
            // IPv4, optionally with port.
            "(?<!\\w)\\d{1,3}(?:\\.\\d{1,3}){3}(?!\\d)$PORT$PATH",
            // Host with a known top level domain. No dot in the look-behind: a leading dot
            // ("..evil.com") must not hide the link.
            "(?<![\\w\\-])(?:[\\w\\-]+\\.)+(?:${topLevelDomains.sortedByDescending { it.length }.joinToString("|")})" +
                    "(?![\\w\\-])$PORT$PATH",
        ).joinToString("|", prefix = "(?:", postfix = ")"),
        RegexOption.IGNORE_CASE
    )

    /** The links in [message], in order. */
    fun find(message: String): Sequence<ChatLink> = regex.findAll(message).map { parse(it.value) }

    /** [text], a match of [regex], split into host and path. */
    fun parse(text: String): ChatLink {
        val scheme = schemeRegex.find(text)?.value
        val rest = if (scheme != null) text.substring(scheme.length) else text

        // A backslash ends the authority too: browsers read it as a slash, so in
        // "https://evil.com\@castcrafter.de" the host is evil.com.
        val authorityEnd = rest.indexOfFirst { it == '/' || it == '\\' || it == '?' || it == '#' }
            .let { if (it < 0) rest.length else it }
        val authority = rest.substring(0, authorityEnd).substringAfterLast('@')
        val path = rest.substring(authorityEnd)

        val host = authority.substringBefore(':')
            .lowercase(Locale.ROOT)
            .trimEnd('.')
            .removePrefix("www.")
            // "https://castcrafter.de,evil.com": no host a browser would open as castcrafter.de.
            .takeIf { it.matches(hostRegex) }
            .orEmpty()

        val lowerScheme = scheme?.lowercase(Locale.ROOT)
        val isIp = host.isNotEmpty() && host.all { it.isDigit() || it == '.' }
        val url = when {
            host.isEmpty() || isIp -> null
            lowerScheme == null -> "https://$text"
            lowerScheme == "http://" || lowerScheme == "https://" -> text
            else -> null
        }?.takeIf { isValidUrl(it) }

        return ChatLink(text, host, path, url)
    }

    /** Whether [url] is a URL a click event may open; links like `castcrafter.de/a|b` are not. */
    private fun isValidUrl(url: String): Boolean = try {
        URI(url).toURL()
        true
    } catch (_: Exception) {
        false
    }
}

/**
 * An entry of the link allowlist (`allowedDomains` of the chat config): a host, optionally
 * followed by a path prefix, e.g. `castcrafter.de` or `twitch.tv/castcrafter`.
 *
 * The host allows itself and its subdomains (`castcrafter.de` allows `shop.castcrafter.de`, but
 * not `evilcastcrafter.de`); the path prefix only allows that path and the paths below it
 * (`twitch.tv/castcrafter` allows `twitch.tv/castcrafter/videos`, but not `twitch.tv/castcrafterx`
 * or `twitch.tv/other`). A path with a `.` or `..` segment never matches a path prefix, see
 * [hasDotSegment].
 */
class AllowedLink private constructor(private val host: String, private val pathPrefix: String) {
    fun allows(link: ChatLink): Boolean {
        if (link.host.isEmpty()) return false
        if (link.host != host && !link.host.endsWith(".$host")) return false
        if (pathPrefix.isEmpty()) return true

        val path = link.path.lowercase(Locale.ROOT)
        if (hasDotSegment(path)) return false
        if (!path.startsWith(pathPrefix)) return false

        val next = path.getOrNull(pathPrefix.length) ?: return true
        return next == '/' || next == '?' || next == '#'
    }

    companion object {
        /**
         * Whether [path] (lowercase) has a `.` or `..` segment, also percent encoded (`%2e`) or
         * between backslashes or encoded slashes. Browsers resolve them, so
         * `discord.gg/castcrafter/../invite` opens `discord.gg/invite`: a path prefix only holds
         * for a path without them.
         */
        private fun hasDotSegment(path: String): Boolean =
            path.substringBefore('?').substringBefore('#')
                .replace("%2e", ".")
                .replace("%2f", "/")
                .replace("%5c", "/")
                .split('/', '\\')
                .any { it == "." || it == ".." }

        fun parse(entry: String): AllowedLink? {
            val trimmed = entry.trim().lowercase(Locale.ROOT)
                .replace(Regex("^[a-z][a-z0-9+.\\-]*://"), "")
                .removePrefix("www.")
            val slash = trimmed.indexOf('/').let { if (it < 0) trimmed.length else it }
            val host = trimmed.substring(0, slash).trimEnd('.')
            if (host.isEmpty()) return null

            val pathPrefix = trimmed.substring(slash).trimEnd('/')
            return AllowedLink(host, pathPrefix)
        }
    }
}
