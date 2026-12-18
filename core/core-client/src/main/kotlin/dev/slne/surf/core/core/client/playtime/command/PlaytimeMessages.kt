package dev.slne.surf.core.core.client.playtime.command

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.playtime.session.PlaytimeSession
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.playtime.streak.LoginStreak
import net.kyori.adventure.audience.Audience
import net.kyori.adventure.text.Component

/**
 * Sends the playtime overview of a player in the language of this audience.
 *
 * [targetName] names the player the overview belongs to; passing `null` addresses the receiver
 * as the owner of the shown playtime.
 */
fun Audience.sendPlaytimeOverview(
    sessions: Collection<PlaytimeSession>,
    streak: LoginStreak?,
    targetName: String? = null,
    serverDisplayName: (String) -> String = { it },
) = sendMessage(playtimeOverview(language(), sessions, streak, targetName, serverDisplayName))

/**
 * The playtime overview of [sendPlaytimeOverview] in [language]. Sessions name their server by its
 * stable name; [serverDisplayName] turns it into the name shown.
 */
fun playtimeOverview(
    language: String,
    sessions: Collection<PlaytimeSession>,
    streak: LoginStreak?,
    targetName: String? = null,
    serverDisplayName: (String) -> String = { it },
): Component {
    fun t(key: String, vararg placeholders: Pair<String, Any?>) =
        SurfTranslations.translate(language, key, *placeholders)

    val current = streak?.currentLoginStreak ?: 0
    val longest = streak?.longestLoginStreak ?: 0

    return buildText {
        appendNewline()
        append(
            if (targetName == null) t("playtime.overview.title-own")
            else t("playtime.overview.title-other", "player" to targetName)
        )

        appendNewline().appendInfoPrefix()
        appendNewline()
        append(t("playtime.overview.total", "playtime" to sessions.sumOf { it.durationSeconds }.formatSeconds()))

        appendNewline()
        append(
            if (current > 0) t("playtime.overview.streak", "current" to current, "longest" to longest)
            else t("playtime.overview.no-streak", "longest" to longest)
        )

        appendNewline().appendInfoPrefix()
        appendCollectionNewLine(sessions.sumPlaytime().entries) { (category, servers) ->
            buildText {
                append(
                    t(
                        "playtime.overview.category",
                        "category" to category,
                        "playtime" to servers.values.sum().formatSeconds()
                    )
                )
                appendCollectionNewLine(servers.entries) { (server, playtime) ->
                    t("playtime.overview.server", "server" to serverDisplayName(server), "playtime" to playtime.formatSeconds())
                }
                appendNewline().appendInfoPrefix()
            }
        }
    }
}
