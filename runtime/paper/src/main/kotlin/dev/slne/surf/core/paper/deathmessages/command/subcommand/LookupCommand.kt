package dev.slne.surf.core.paper.deathmessages.command.subcommand

import dev.jorel.commandapi.arguments.MapArgumentBuilder
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.optionalArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.font.toSmallCaps
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.api.core.messages.pagination.Pagination
import dev.slne.surf.api.core.service.PlayerLookupService
import dev.slne.surf.api.core.util.dateTimeFormatter
import dev.slne.surf.api.paper.command.executors.playerExecutorSuspend
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.paper.deathmessages.command.sendDeathInfoMessage
import dev.slne.surf.core.paper.deathmessages.database.Death
import dev.slne.surf.core.paper.deathmessages.database.service.DeathLookupService
import dev.slne.surf.core.paper.deathmessages.permissions.PermissionList
import java.time.Instant
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.World
import org.bukkit.entity.Player

private data class DeathRenderData(
    val names: Map<UUID, String>,
    val record: Death
)

private val deathPagination = Pagination<DeathRenderData> {
    title {
        info("Suchergebnisse".toSmallCaps(), TextDecoration.BOLD)
    }
    resultsPerPage = 10

    rowRenderer { (names, record), _ ->
        listOf(
            buildText {
                appendLinePrefix()

                append {
                    spacer(record.diedAt.formatAgo())
                        .hoverEvent(buildText {
                            info("Datum: ")
                            spacer(dateTimeFormatter.format(record.diedAt))
                        })
                }

                appendSpace()
                spacer("-")
                appendSpace()

                append {
                    val name = names[record.playerUuid] ?: "#Unbekannt"
                    variableValue(name)

                    hoverEvent(buildText {
                        info("UUID: ")
                        variableValue(record.playerUuid.toString())
                        appendNewline()
                        spacer("Klicke, um das Profil zu öffnen.")
                    })
                    if (name != "#Unbekannt") {
                        clickOpensUrl("https://laby.net/$name")
                    }
                }


                append {
                    appendSpace()
                    info("starb bei")
                    appendSpace()

                    val loc = record.location
                    variableValue("${loc.blockX} ${loc.blockY} ${loc.blockZ}")
                    appendSpace()
                    spacer("(${record.location.world.name})")

                    hoverEvent(buildText {
                        spacer(
                            "Klicke, um den Eintrag im Detail zu sehen!",
                            TextDecoration.UNDERLINED
                        )
                    })
                    clickEvent(
                        ClickEvent.callback { audience ->
                            val player = audience as? Player ?: return@callback
                            player.sendDeathInfoMessage(record)
                        }
                    )
                }
            }
        )
    }
}

fun lookupCommand() = subcommand("lookup") {
    withPermission(PermissionList.PLAYER_DEATH_LOOKUP_COMMAND)

    optionalArgument(
        MapArgumentBuilder<String, String>("query", ' ')
            .withKeyMapper { it.lowercase() }
            .withValueMapper { it }
            .withKeyList(listOf("--player", "--time", "--radius", "--page", "--limit", "--world"))
            .withoutValueList(true)
            .build()
    )

    playerExecutorSuspend { player, args ->
        val query: Map<String, String>? by args

        val queryMap = query
        val filter = if (queryMap == null) {
            DeathLookupFilter.empty(player)
        } else {
            queryMap.parseDeathFilters(player) ?: return@playerExecutorSuspend
        }
        val page = queryMap?.get("--page")?.toIntOrNull() ?: 1

        player.sendText {
            info("Es wird nach Todes-Einträgen gesucht…")
        }

        val deaths = DeathLookupService.lookup(filter)

        if (deaths.isEmpty()) {
            player.sendText {
                appendErrorPrefix()
                error("Es wurden keine Tode gefunden.")
            }
            return@playerExecutorSuspend
        }

        val names = ConcurrentHashMap<UUID, String>()

        coroutineScope {
            deaths.map { it.playerUuid }.distinct().forEach { uuid ->
                launch {
                    val name = PlayerLookupService.getUsername(uuid)
                    names[uuid] = name ?: uuid.toString()
                }
            }
        }

        val renderData = deaths.map { DeathRenderData(names, it) }

        player.sendText {
            append(deathPagination.renderComponent(renderData, page))
        }
    }
}

private val rangeRegex by lazy { Regex("""(\d+)([smhdw])""", RegexOption.IGNORE_CASE) }

private fun resolveWorld(name: String): World? =
    server.getWorld(name) ?: server.worlds.firstOrNull { it.name.equals(name, ignoreCase = true) }

private suspend fun Map<String, String>.parseDeathFilters(player: Player): DeathLookupFilter? {
    val playerUuid = this["--player"]?.let { PlayerLookupService.getUuid(it) }

    val radius = (this["--radius"] ?: this["--range"])?.toDoubleOrNull()

    val after = this["--time"]?.let { rangeStr ->
        val match = rangeRegex.find(rangeStr.trim()) ?: return@let null
        val (valueStr, unit) = match.destructured
        val value = valueStr.toLongOrNull() ?: return@let null

        val seconds = when (unit.lowercase()) {
            "s" -> value
            "m" -> value * 60
            "h" -> value * 3600
            "d" -> value * 86400
            "w" -> value * 604800
            else -> 0L
        }
        OffsetDateTime.now().minusSeconds(seconds)
    }

    val requestedWorld = this["--world"]
    val world = when {
        requestedWorld != null -> resolveWorld(requestedWorld) ?: run {
            player.sendText {
                appendErrorPrefix()
                error("Die Welt ")
                variableValue(requestedWorld)
                error(" existiert nicht.")
                appendNewline()
                info("Verfügbare Welten: ")
                variableValue(server.worlds.joinToString(", ") { it.name })
            }
            return null
        }

        radius != null -> player.world
        else -> null
    }

    return DeathLookupFilter(
        playerUuid = playerUuid,
        after = after,
        radius = radius,
        centerX = player.location.x,
        centerY = player.location.y,
        centerZ = player.location.z,
        world = world,
        limit = this["--limit"]?.toIntOrNull() ?: 50
    )
}

data class DeathLookupFilter(
    val playerUuid: UUID?,
    val after: OffsetDateTime?,
    val radius: Double?,
    val centerX: Double,
    val centerY: Double,
    val centerZ: Double,
    val world: World?,
    val limit: Int
) {
    companion object {
        fun empty(player: Player) = DeathLookupFilter(
            null, null, null,
            player.location.x, player.location.y, player.location.z,
            null, 50
        )
    }
}


private fun OffsetDateTime.formatAgo(): String {
    val then = toInstant()
    val now = Instant.now()

    val totalSeconds = ChronoUnit.SECONDS.between(then, now)
    if (totalSeconds < 1) return "now"

    val seconds = totalSeconds % 60
    val totalMinutes = totalSeconds / 60
    val minutes = totalMinutes % 60
    val totalHours = totalMinutes / 60
    val hours = totalHours % 24
    val totalDays = totalHours / 24
    val days = totalDays % 30
    val totalMonths = totalDays / 30
    val months = totalMonths % 12
    val years = totalMonths / 12

    return when {
        years > 0 -> "%d.%02dy ago".format(years, months)
        totalMonths > 0 -> "%d.%02dmo ago".format(totalMonths, days)
        totalDays > 0 -> "%d.%02dd ago".format(totalDays, hours)
        totalHours > 0 -> "%d.%02dh ago".format(totalHours, minutes)
        totalMinutes > 0 -> "%d.%02dm ago".format(totalMinutes, seconds)
        else -> "%d.%02ds ago".format(seconds, 0)
    }
}

private fun SurfComponentBuilder.appendLinePrefix() = darkSpacer("»").appendSpace()