package dev.slne.surf.core.core.client.clan.command

import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.pagination.Pagination
import dev.slne.surf.core.api.clan.clan.Clan
import dev.slne.surf.core.api.clan.member.ClanMemberRole
import dev.slne.surf.core.api.player.PlayerViewer
import dev.slne.surf.core.core.client.clan.components.ClanComponents
import dev.slne.surf.core.core.client.clan.components.render
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.client.util.usernameOrUuid
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.clan.clan.ClanImpl
import java.time.Duration
import java.time.OffsetDateTime
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration

data class ClanMemberData(
    val memberName: String,
    val role: ClanMemberRole,
    val currentServer: String?,
    val lastActiveAt: OffsetDateTime,
    val isActive: Boolean
) {
    /** Online first, then active but offline, then inactive. */
    val activityRank get() = if (currentServer != null) 0 else if (isActive) 1 else 2
}

/** How many members one page of `/clan members` lists. */
const val CLAN_MEMBERS_PER_PAGE = 10

/**
 * Renders in [language] how long ago [timestamp] was, in the coarsest unit that still carries
 * information: "Gerade eben", "Vor 5 Minuten", "Vor 3 Stunden", "Vor 12 Tagen".
 *
 * A [timestamp] that is not in the past — clock skew between servers, or the created_at fallback
 * landing a moment ahead — falls through to "just now" rather than rendering a negative amount.
 */
fun formatTimeAgo(timestamp: OffsetDateTime, now: OffsetDateTime, language: String): Component {
    val elapsed = Duration.between(timestamp, now)

    val days = elapsed.toDays()
    if (days > 0) return SurfTranslations.translate(language, "clan.members.days-ago", "count" to days)

    val hours = elapsed.toHours()
    if (hours > 0) return SurfTranslations.translate(language, "clan.members.hours-ago", "count" to hours)

    val minutes = elapsed.toMinutes()
    if (minutes > 0) return SurfTranslations.translate(language, "clan.members.minutes-ago", "count" to minutes)

    return SurfTranslations.translate(language, "clan.members.just-now")
}

private val MEMBER_ORDER = compareBy<ClanMemberData> { it.activityRank }
    .thenByDescending { it.role }
    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.memberName }

/**
 * Looks up every member of [clan], ordered by activity status, then clan rank, then name. A
 * member [viewer] may not see (vanished) is listed as offline.
 */
suspend fun collectClanMemberData(clan: Clan, viewer: PlayerViewer): List<ClanMemberData> {
    val members = clan.members
    val data = arrayOfNulls<ClanMemberData>(members.size)
    val now = OffsetDateTime.now()

    supervisorScope {
        var index = 0
        for (member in members) {
            val slot = index++
            launch {
                data[slot] = ClanMemberData(
                    usernameOrUuid(member.uuid),
                    member.role,
                    PlayerVisibility.network.findOnlinePlayer(viewer, member.uuid)?.currentServer?.displayName,
                    member.lastActiveAt,
                    member.isActiveAt(now)
                )
            }
        }
    }

    return data.filterNotNull().sortedWith(MEMBER_ORDER)
}

suspend fun clanMembersPagination(clan: ClanImpl, language: String): Pagination<ClanMemberData> {
    val clanInformationHover = ClanComponents.renderClanInformationHover(clan, language)
    val now = OffsetDateTime.now()

    return translatedPagination(language) {
        title { append(SurfTranslations.translate(language, "clan.members.title", "clan" to clanInformationHover)) }

        resultsPerPage = CLAN_MEMBERS_PER_PAGE

        rowRenderer { member, _ ->
            listOf(
                buildText {
                    darkSpacer(">")
                    appendSpace()
                    if (member.currentServer != null) {
                        append {
                            darkSpacer("[")
                            success("🌎", TextDecoration.BOLD)
                            darkSpacer("]")
                            appendSpace()
                            white(member.memberName)
                            hoverEvent(
                                SurfTranslations.translate(language, "clan.members.online-hover", "server" to member.currentServer)
                            )
                        }
                    } else {
                        append {
                            darkSpacer("[")
                            if (member.isActive) {
                                text("🌎", Colors.GRAY)
                            } else {
                                // Two codepoints, so the trailing z can fade into a lighter blue.
                                text("𝗓", Colors.PRIMARY)
                                text("ᶻ", Colors.INFO)
                            }
                            darkSpacer("]")
                            appendSpace()
                            text(
                                member.memberName,
                                if (member.isActive) Colors.WHITE else Colors.GRAY
                            )
                            hoverEvent(
                                SurfTranslations.translate(
                                    language, "clan.members.last-seen",
                                    "ago" to formatTimeAgo(member.lastActiveAt, now, language),
                                    "date" to member.lastActiveAt.formatDateTime(language),
                                )
                            )
                        }
                    }
                    appendSpace()
                    spacer("(")
                    append(member.role.render(language))
                    spacer(")")
                }
            )
        }
    }
}
