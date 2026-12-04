package dev.slne.surf.core.core.client.clan.command

private val DISCORD_LINK_REGEX =
    """^(?:https?://)?(?:www\.)?(?:discord\.gg|discord(?:app)?\.com/invite)/[A-Za-z0-9-]+/?$""".toRegex()

/** The literal a player passes to remove their clan's Discord link. */
const val REMOVE_DISCORD_LINK = "remove"

/** Whether [input] asks to remove the Discord link. */
fun isRemoveDiscordLink(input: String) = input.equals(REMOVE_DISCORD_LINK, ignoreCase = true)

val DISCORD_LINK_SUGGESTIONS = listOf(
    "https://discord.gg/castcrafter",
    "https://discord.com/invite/castcrafter",
    REMOVE_DISCORD_LINK
)

fun isValidDiscordInvite(link: String) = link.matches(DISCORD_LINK_REGEX)

private val URL_SCHEME_REGEX = """^https?://""".toRegex(RegexOption.IGNORE_CASE)

/**
 * [link] as an absolute `https://` URL: a missing scheme is added and `http` is raised to `https`.
 * Stored invites are normalized, so a click event always opens a valid URL; links stored before
 * that are normalized again when they are rendered.
 */
fun normalizeDiscordInvite(link: String): String = "https://" + link.trim().replaceFirst(URL_SCHEME_REGEX, "")
