package dev.slne.surf.core.core.client.playtime.command

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.playtime.session.PlaytimeStreakPause
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import net.kyori.adventure.audience.Audience

/*
 * The answers of `/surfcore playtime`, each rendered in the language of the receiving audience.
 */

fun Audience.sendRecalculateAllStarted() = sendTranslated("playtime.recalculate.all-started")

fun Audience.sendRecalculateAllFinished(count: Int) =
    sendTranslated("playtime.recalculate.all-finished", "count" to count)

fun Audience.sendStreakRecalculated(
    playerName: String,
    currentLoginStreak: Int,
    longestLoginStreak: Int
) = sendTranslated(
    "playtime.recalculate.finished",
    "player" to playerName,
    "current" to currentLoginStreak,
    "longest" to longestLoginStreak
)

fun Audience.sendStreakPauseCreated(pause: PlaytimeStreakPause) {
    val language = language()
    sendTranslated(
        "playtime.pause.created",
        "id" to pause.id.toString(),
        "from" to pause.startDate.formatPauseDate(language),
        "to" to pause.endDate.formatPauseDate(language)
    )
}

fun Audience.sendStreakPauseDeleted(pauseId: Long) =
    sendTranslated("playtime.pause.deleted", "id" to pauseId.toString())

fun Audience.sendStreakPauseList(pauses: List<PlaytimeStreakPause>) {
    val language = language()

    sendMessage(buildText {
        append(translate("playtime.pause.list-title"))

        for (pause in pauses) {
            appendNewline()
            append(
                SurfTranslations.translate(
                    language,
                    "playtime.pause.list-entry",
                    "id" to pause.id.toString(),
                    "from" to pause.startDate.formatPauseDate(language),
                    "to" to pause.endDate.formatPauseDate(language)
                )
            )
        }
    })
}

private val pauseDateFormatters = ConcurrentHashMap<String, DateTimeFormatter>()

/** This date written with the pattern of `playtime.pause.date-pattern` in [language]. */
fun LocalDate.formatPauseDate(language: String): String {
    val pattern = SurfTranslations.translator.raw("playtime.pause.date-pattern", language)
    return format(pauseDateFormatters.computeIfAbsent(pattern) { DateTimeFormatter.ofPattern(it) })
}
