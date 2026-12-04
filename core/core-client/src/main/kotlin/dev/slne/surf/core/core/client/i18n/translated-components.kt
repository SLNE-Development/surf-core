package dev.slne.surf.core.core.client.i18n

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.pagination.PageButton
import dev.slne.surf.api.core.messages.pagination.Pagination
import dev.slne.surf.api.core.messages.pagination.PaginationBuilder
import dev.slne.surf.core.core.common.i18n.DateTimePatterns
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.ceil
import kotlin.time.Duration
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent

/*
 * Building blocks for translated messages that the text format cannot express on its own: dates,
 * durations, paginated lists and confirmation buttons. See docs/translations.md.
 */

private val dateTimeFormatters = ConcurrentHashMap<Pair<String, String>, DateTimeFormatter>()

/**
 * This moment written with the pattern of `common.time.date-time-pattern` in [language]
 * (`dd.MM.yyyy HH:mm` in German), with month and day names in [language]. An unusable pattern
 * (an edit the microservice did not refuse, a stale cache) falls back to
 * [DateTimePatterns.FALLBACK].
 */
fun OffsetDateTime.formatDateTime(language: String): String {
    val pattern = SurfTranslations.translator.raw(DateTimePatterns.DATE_TIME_KEY, language)
    return format(dateTimeFormatters.computeIfAbsent(pattern to language) { (p, l) -> DateTimePatterns.formatter(p, l) })
}

/**
 * This duration in whole days, hours and minutes in [language], e.g. "1 Tag : 2 Stunden", in the
 * variable value colour like surf-api's `CommonComponents.formatTime`. Parts that are zero are left
 * out; a duration below one minute reads as nothing, so round up first where that matters.
 */
fun Duration.formatDuration(language: String): Component = buildText {
    val parts = listOf(
        "common.time.days" to inWholeDays,
        "common.time.hours" to inWholeHours % 24,
        "common.time.minutes" to inWholeMinutes % 60,
    ).filter { (_, value) -> value > 0 }

    parts.forEachIndexed { index, (key, value) ->
        if (index > 0) spacer(SurfTranslations.translator.raw("common.time.separator", language))
        append(SurfTranslations.translate(language, key, "count" to value).color(Colors.VARIABLE_VALUE))
    }
}

/**
 * A [Pagination] whose page buttons are labelled in [language]; [block] configures it like
 * `Pagination { … }`. Build it per message, it is cheap.
 */
fun <T> translatedPagination(language: String, block: PaginationBuilder<T>.() -> Unit): Pagination<T> = Pagination {
    firstPageButton = pageButton(Pagination.DEFAULT_FIRST_PAGE_BUTTON, "common.pagination.first-page", language)
    previousPageButton = pageButton(Pagination.DEFAULT_PREVIOUS_PAGE_BUTTON, "common.pagination.previous-page", language)
    nextPageButton = pageButton(Pagination.DEFAULT_NEXT_PAGE_BUTTON, "common.pagination.next-page", language)
    lastPageButton = pageButton(Pagination.DEFAULT_LAST_PAGE_BUTTON, "common.pagination.last-page", language)
    block()
}

private fun pageButton(default: PageButton, key: String, language: String): PageButton = PageButton(
    default.text,
    default.enabledStyle.hoverEvent(
        HoverEvent.showText(Component.text(SurfTranslations.translator.raw(key, language), Colors.INFO))
    ),
    default.disabledStyle,
)

/**
 * The error for a [page] beyond the last page of [size] entries, `null` if the page exists. surf-api's
 * own message for it is German only, so check this before rendering a translated pagination.
 */
fun unknownPageMessage(language: String, page: Int, size: Int, perPage: Int = Pagination.DEFAULT_RESULTS_PER_PAGE): Component? {
    val pages = ceil(size / perPage.toDouble()).toInt().coerceAtLeast(1)
    if (page <= pages) return null
    return SurfTranslations.translate(language, "common.pagination.unknown-page", "page" to page, "pages" to pages)
}

/**
 * Asks for confirmation of a destructive action in [language]: the warning prefix, [question], and
 * the confirm button of `common.confirmation.button` that runs [click]; hovering it shows
 * [warning] (a plain text) inside `common.confirmation.hover`.
 */
fun translatedConfirmation(language: String, question: Component, warning: String, click: ClickEvent<*>): Component =
    buildText {
        appendWarningPrefix()
        append(question)
        appendSpace()
        append(
            SurfTranslations.translate(language, "common.confirmation.button")
                .hoverEvent(SurfTranslations.translate(language, "common.confirmation.hover", "warning" to warning))
                .clickEvent(click)
        )
    }
