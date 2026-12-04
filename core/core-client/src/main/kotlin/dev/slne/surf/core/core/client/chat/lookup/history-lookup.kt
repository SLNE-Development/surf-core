package dev.slne.surf.core.core.client.chat.lookup

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.clickOpensUrl
import dev.slne.surf.core.api.chat.entry.HistoryEntry
import dev.slne.surf.core.api.chat.entry.HistoryFilter
import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.chat.message.format.appendLinePrefix
import dev.slne.surf.core.core.client.chat.util.formatAgo
import dev.slne.surf.core.core.client.chat.util.formatTime
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.text.format.TextDecoration

/**
 * One row of the lookup.
 *
 * @property senderNames the names of the senders and deleters of the entries, see [resolveSenderNames]
 */
data class RenderData(
    val senderNames: Map<UUID, String>,
    val entry: HistoryEntry
)

/** How many results one page of the lookup shows. */
const val LOOKUP_RESULTS_PER_PAGE = 10

/** The pages of lookup results in [language]. */
fun lookupPagination(language: String) = translatedPagination<RenderData>(language) {
    title {
        append(SurfTranslations.translate(language, "chat.lookup.title"))
    }
    resultsPerPage = LOOKUP_RESULTS_PER_PAGE

    rowRenderer { (senderNames, entry), _ ->
        listOf(
            buildText {
                appendLinePrefix()
                append {
                    appendSpace()
                    spacer(entry.sentAt.formatAgo())
                    if (entry.deleted) {
                        decorate(TextDecoration.STRIKETHROUGH)
                    }

                    hoverEvent(buildText {
                        spacer(entry.sentAt.formatTime())
                    })
                }
                appendSpace()
                if (entry.deleted) {
                    append {
                        error("✘")
                        hoverEvent(
                            SurfTranslations.translate(
                                language, "chat.lookup.deleted-hover",
                                "deleter" to (entry.deletedBy?.let { senderNames[it] ?: it.toString() }
                                    ?: SurfTranslations.translator.raw("chat.lookup.deleted-by-system", language)),
                                "time" to (entry.deletedAt?.formatTime() ?: "-"),
                            )
                        )
                    }
                } else {
                    spacer("-")
                }
                appendSpace()
                append {
                    val name = senderNames[entry.senderUuid]
                        ?: SurfTranslations.translator.raw("chat.lookup.unknown-sender", language)
                    variableValue(name)
                    if (entry.deleted) {
                        decorate(TextDecoration.STRIKETHROUGH)
                    }
                    hoverEvent(SurfTranslations.translate(language, "chat.lookup.profile-hover"))
                    clickOpensUrl("https://laby.net/$name")
                }
                appendSpace()
                append {
                    append(SurfTranslations.translate(language, "chat.lookup.wrote"))
                    if (entry.deleted) {
                        decorate(TextDecoration.STRIKETHROUGH)
                    }
                    hoverEvent(SurfTranslations.translate(language, "chat.lookup.server-hover", "server" to entry.server))
                }
                appendSpace()
                append {
                    text(entry.message.take(20), Colors.WHITE)
                    if (entry.message.length > 20) {
                        text("...", Colors.GRAY)
                    }
                    if (entry.deleted) {
                        decorate(TextDecoration.STRIKETHROUGH)
                    }

                    hoverEvent(buildText {
                        text(entry.message, Colors.WHITE)
                    })
                }
                appendSpace()
                spacer("(")
                variableValue(entry.messageType.value)
                spacer(")")
            }
        )
    }
}

/** The names of the senders and deleters of the entries of [history]. */
suspend fun resolveSenderNames(history: List<HistoryEntry>): Map<UUID, String> {
    val names = ConcurrentHashMap<UUID, String>()

    coroutineScope {
        val pending = ObjectOpenHashSet<UUID>()

        for (entry in history) {
            for (uuid in listOfNotNull(entry.senderUuid, entry.deletedBy)) {
                if (!pending.add(uuid)) continue

                launch {
                    names[uuid] = SurfPlayer(uuid).lastKnownNameOrUuid()
                }
            }
        }
    }

    return names
}

private val rangeRegex = Regex("""(\d+)([smhdw])""", RegexOption.IGNORE_CASE)

private fun parseRangeToMillis(input: String): Long? {
    val match = rangeRegex.matchEntire(input.trim()) ?: return null

    val (valueStr, unit) = match.destructured
    val value = valueStr.toLongOrNull() ?: return null

    val millis = when (unit.lowercase()) {
        "s" -> value * 1000
        "m" -> value * 60 * 1000
        "h" -> value * 60 * 60 * 1000
        "d" -> value * 24 * 60 * 60 * 1000
        "w" -> value * 7 * 24 * 60 * 60 * 1000
        else -> return null
    }

    return millis
}

/** The lookup filters whose value is a player name. */
val playerFilterKeys = listOf("--sender", "--receiver", "--deletedBy")

/**
 * The filters of a lookup query: either a [Valid] filter or the name of a player filter value that
 * does not belong to any known player, in which case no query may run.
 */
sealed interface ParsedLookupFilters {
    data class Valid(val filter: HistoryFilter) : ParsedLookupFilters
    data class UnknownPlayer(val key: String, val name: String) : ParsedLookupFilters

    /** The [value] of the filter [key] cannot be parsed; no query may run without that filter. */
    data class Invalid(val key: String, val value: String) : ParsedLookupFilters
}

/**
 * Parses the lookup filters; player names are resolved with [resolvePlayer]. No filter is ever
 * silently dropped: an unknown player name makes the whole query
 * [ParsedLookupFilters.UnknownPlayer], any other value that cannot be parsed
 * [ParsedLookupFilters.Invalid]. `--limit` is capped at [HistoryFilter.MAX_LIMIT].
 */
suspend fun Map<String, String>.parseFilters(
    resolvePlayer: suspend (String) -> UUID?,
): ParsedLookupFilters {
    val players = HashMap<String, UUID>()
    for (key in playerFilterKeys) {
        val name = this[key]?.trim() ?: continue
        players[key] = name.takeIf { it.isNotEmpty() }?.let { resolvePlayer(it) }
            ?: return ParsedLookupFilters.UnknownPlayer(key, name)
    }

    fun <T : Any> parse(key: String, parser: (String) -> T?): T? {
        val value = this[key]?.trim() ?: return null
        return parser(value) ?: throw InvalidFilter(key, value)
    }

    return try {
        ParsedLookupFilters.Valid(HistoryFilter(
            messageUuid = parse("--messageUuid") { runCatching { UUID.fromString(it) }.getOrNull() },
            senderUuid = players["--sender"],
            receiverUuid = players["--receiver"],
            messageType = parse("--type") { it.takeIf(String::isNotEmpty)?.let { type -> MessageType(type.uppercase()) } },
            after = parse("--range") { range ->
                parseRangeToMillis(range)?.let { OffsetDateTime.now().minus(it, ChronoUnit.MILLIS) }
            },
            server = this["--server"],
            deleted = parse("--deleted") { it.lowercase().toBooleanStrictOrNull() },
            deletedBy = players["--deletedBy"],
            limit = parse("--limit") { limit ->
                limit.toIntOrNull()?.takeIf { it > 0 }?.coerceAtMost(HistoryFilter.MAX_LIMIT)
            } ?: 50,
            message = this["--message"]?.trim()?.removeSurrounding("\"")?.takeIf { it.isNotEmpty() },
        ))
    } catch (e: InvalidFilter) {
        ParsedLookupFilters.Invalid(e.key, e.value)
    }
}

private class InvalidFilter(val key: String, val value: String) : RuntimeException(null, null, false, false)
