package dev.slne.surf.core.paper.deathmessages.command.subcommand

import dev.jorel.commandapi.arguments.MapArgumentBuilder
import dev.jorel.commandapi.kotlindsl.getValue
import dev.jorel.commandapi.kotlindsl.optionalArgument
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.core.messages.Colors
import dev.slne.surf.api.core.messages.joinToComponent
import dev.slne.surf.api.core.service.PlayerLookupService
import dev.slne.surf.api.paper.extensions.server
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.formatDateTime
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.i18n.translatedPagination
import dev.slne.surf.core.core.client.i18n.unknownPageMessage
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.command.playerExecutorSuspend
import dev.slne.surf.core.paper.deathmessages.command.sendDeathInfoMessage
import dev.slne.surf.core.paper.deathmessages.command.unknownText
import dev.slne.surf.core.paper.deathmessages.database.Death
import dev.slne.surf.core.paper.deathmessages.database.service.DeathLookupService
import dev.slne.surf.core.core.client.i18n.language
import java.time.Instant
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.World
import org.bukkit.entity.Player

private const val RESULTS_PER_PAGE = 10

/** One row of the results: the death and the names of the players found (`null`: unknown). */
private data class DeathRenderData(
    val names: Map<UUID, String?>,
    val record: Death
)

private fun deathPagination(language: String) = translatedPagination<DeathRenderData>(language) {
    title { append(SurfTranslations.translate(language, "deathmessages.lookup.title")) }
    resultsPerPage = RESULTS_PER_PAGE

    rowRenderer { (names, record), _ ->
        val name = names[record.playerUuid]

        val ago = record.diedAt.formatAgo(language).hoverEvent(
            SurfTranslations.translate(language, "deathmessages.lookup.row-time-hover", "date" to record.diedAt.formatDateTime(language))
        )

        var player = Component.text(name ?: unknownText(language), Colors.VARIABLE_VALUE).hoverEvent(
            SurfTranslations.translate(language, "deathmessages.lookup.row-player-hover", "uuid" to record.playerUuid.toString())
        )
        if (name != null) player = player.clickEvent(ClickEvent.openUrl("https://laby.net/$name"))

        val locationText = SurfTranslations.translate(
            language, "deathmessages.lookup.row-location",
            "coordinates" to record.blockCoordinates(),
            // a death on another server shows that server instead of a world of this one
            "world" to (record.world?.name ?: record.server ?: unknownText(language)),
        )
            .hoverEvent(SurfTranslations.translate(language, "deathmessages.lookup.row-location-hover"))
            .clickEvent(ClickEvent.callback { audience ->
                val viewer = audience as? Player ?: return@callback
                viewer.sendDeathInfoMessage(record)
            })

        listOf(
            SurfTranslations.translate(
                language, "deathmessages.lookup.row",
                "ago" to ago, "player" to player, "location" to locationText,
            )
        )
    }
}

/**
 * `/death lookup [--player name] [--time 2h] [--radius 30] [--world name] [--server name|all]
 * [--limit 50] [--page 1]`. Without `--server` only the deaths of this server are searched.
 */
fun lookupCommand() = subcommand("lookup") {
    withPermission(CorePermissions.DeathMessages.TEAM_DEATH_LOOKUP)

    optionalArgument(
        MapArgumentBuilder<String, String>("query", ' ')
            .withKeyMapper { it.lowercase() }
            .withValueMapper { it }
            .withKeyList(listOf("--player", "--time", "--radius", "--page", "--limit", "--world", "--server"))
            .withoutValueList(true)
            .build()
    )

    playerExecutorSuspend { player, args ->
        val query: Map<String, String>? by args
        val language = player.language()

        val filter = (query ?: emptyMap()).parseDeathFilters(player)
        val page = query?.get("--page")?.let { LookupArguments.page(it) ?: player.invalidArgument("--page", it) } ?: 1

        player.sendMessage(SurfTranslations.translate(language, "deathmessages.lookup.searching"))

        val deaths = DeathLookupService.lookup(filter, ConfigStore.identity.server, server.worlds.map { it.uid })
        if (deaths.isEmpty()) failCommand(SurfTranslations.translate(language, "deathmessages.lookup.empty"))
        unknownPageMessage(language, page, deaths.size, RESULTS_PER_PAGE)?.let { failCommand(it) }

        val names = ConcurrentHashMap<UUID, Optional<String>>()
        coroutineScope {
            deaths.map { it.playerUuid }.distinct().forEach { uuid ->
                launch { names[uuid] = Optional.ofNullable(PlayerLookupService.getUsername(uuid)) }
            }
        }
        val resolvedNames = names.mapValues { (_, name) -> name.orElse(null) }

        player.sendMessage(deathPagination(language).renderComponent(deaths.map { DeathRenderData(resolvedNames, it) }, page))
    }
}

private fun resolveWorld(name: String): World? =
    server.getWorld(name) ?: server.worlds.firstOrNull { it.name.equals(name, ignoreCase = true) }

/** Fails the command: [value] is no valid value of [argument]. */
private fun Player.invalidArgument(argument: String, value: String): Nothing =
    failCommand(translate("deathmessages.lookup.invalid-argument", "argument" to argument, "value" to value))

/** The filter of this query; the command fails on an unknown player or world or a value that does not parse. */
private suspend fun Map<String, String>.parseDeathFilters(player: Player): DeathLookupFilter {
    val playerUuid = this["--player"]?.let { name ->
        PlayerLookupService.getUuid(name) ?: failCommand(player.translate("common.command.player-not-found"))
    }

    val radius = this["--radius"]?.let { LookupArguments.radius(it) ?: player.invalidArgument("--radius", it) }
    val after = this["--time"]?.let { text ->
        val duration = LookupArguments.duration(text) ?: player.invalidArgument("--time", text)
        OffsetDateTime.now().minusSeconds(duration.inWholeSeconds)
    }
    val limit = this["--limit"]?.let { LookupArguments.limit(it) ?: player.invalidArgument("--limit", it) }
        ?: LookupArguments.DEFAULT_LIMIT

    val requestedWorld = this["--world"]
    val world = when {
        requestedWorld != null -> resolveWorld(requestedWorld) ?: failCommand(
            player.translate(
                "deathmessages.lookup.unknown-world",
                "world" to requestedWorld,
                "worlds" to server.worlds.joinToComponent { Component.text(it.name, Colors.VARIABLE_VALUE) },
            )
        )

        radius != null -> player.world
        else -> null
    }

    // a world or radius is one of this server's; otherwise this server unless --server says else
    val ownServer = ConfigStore.identity.server
    val requestedServer = this["--server"]?.let(LookupArguments::server)
    val serverFilter = if (world != null) ownServer else if (this.containsKey("--server")) requestedServer else ownServer

    return DeathLookupFilter(
        playerUuid = playerUuid,
        after = after,
        radius = radius,
        centerX = player.location.x,
        centerY = player.location.y,
        centerZ = player.location.z,
        worldUuid = world?.uid,
        server = serverFilter,
        limit = limit,
    )
}

/** How long ago this was, compact: `vor 1.05h` / `1.05h ago` (one hour, five minutes). */
private fun OffsetDateTime.formatAgo(language: String): Component {
    val totalSeconds = ChronoUnit.SECONDS.between(toInstant(), Instant.now())
    if (totalSeconds < 1) return SurfTranslations.translate(language, "deathmessages.lookup.ago-now")

    val totalMinutes = totalSeconds / 60
    val totalHours = totalMinutes / 60
    val totalDays = totalHours / 24
    val totalMonths = totalDays / 30
    val years = totalMonths / 12

    val (unit, major, minor) = when {
        years > 0 -> Triple("years", years, totalMonths % 12)
        totalMonths > 0 -> Triple("months", totalMonths, totalDays % 30)
        totalDays > 0 -> Triple("days", totalDays, totalHours % 24)
        totalHours > 0 -> Triple("hours", totalHours, totalMinutes % 60)
        totalMinutes > 0 -> Triple("minutes", totalMinutes, totalSeconds % 60)
        else -> Triple("seconds", totalSeconds, 0L)
    }

    return SurfTranslations.translate(language, "deathmessages.lookup.ago-$unit", "value" to "%d.%02d".format(major, minor))
}
