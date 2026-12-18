package dev.slne.surf.core.core.client.playtime.command

import dev.slne.surf.core.api.player.SurfPlayer
import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.playtime.config.PlaytimeConfigManager
import dev.slne.surf.core.core.client.playtime.service.PlaytimeService
import dev.slne.surf.core.core.client.playtime.service.PlaytimeStreakService
import dev.slne.surf.core.core.common.player.lastKnownNameOrUuid
import java.util.*
import kotlin.system.measureTimeMillis
import net.kyori.adventure.audience.Audience

/**
 * The playtime commands every platform runs; the platforms only parse the arguments. Every answer
 * is rendered in the language of the [Audience] that ran the command.
 */
object PlaytimeCommands {
    /** The arguments of `/surfcore playtime recalculate`. */
    const val RECALCULATE_ARGUMENTS = "[player]"

    /** The arguments of `/surfcore playtime pause`. */
    const val PAUSE_ARGUMENTS = "<create|delete|list>"

    suspend fun showOwn(audience: Audience, player: UUID) {
        audience.sendPlaytimeOverview(
            sessions = PlaytimeService.getAndLoadSessions(player),
            streak = PlaytimeStreakService.loadOrCalculateStreak(player)
        )
    }

    suspend fun showOther(audience: Audience, target: SurfPlayer?): CommandOutcome {
        target ?: return failure(audience.translate(PLAYER_NOT_FOUND_KEY))

        audience.sendPlaytimeOverview(
            sessions = PlaytimeService.getAndLoadSessions(target.uuid),
            streak = PlaytimeStreakService.loadOrCalculateStreak(target.uuid),
            targetName = target.lastKnownNameOrUuid()
        )
        return CommandOutcome.Silent
    }

    suspend fun reload(audience: Audience): CommandOutcome {
        var reloaded: Boolean
        val millis = measureTimeMillis { reloaded = PlaytimeConfigManager.reload() }
        if (!reloaded) {
            return failure(audience.translate("common.config.reload-failed", "feature" to PlaytimeConfigManager.FEATURE))
        }
        return reply(audience.translate("playtime.admin.reloaded", "millis" to millis))
    }

    /** Recalculates the login streak of [target], or of every player when [all] is set. */
    suspend fun recalculate(audience: Audience, target: SurfPlayer?, all: Boolean): CommandOutcome {
        if (all) {
            audience.sendRecalculateAllStarted()
            audience.sendRecalculateAllFinished(PlaytimeStreakService.recalculateAllPlaytimeStreaks())
            return CommandOutcome.Silent
        }

        target ?: return failure(audience.translate(PLAYER_NOT_FOUND_KEY))
        val name = target.lastKnownNameOrUuid()

        val streak = PlaytimeStreakService.recalculatePlaytimeStreak(target.uuid)
            ?: return reply(audience.translate("playtime.recalculate.no-sessions", "player" to name))

        PlaytimeStreakService.invalidateCache(target.uuid)
        audience.sendStreakRecalculated(
            playerName = name,
            currentLoginStreak = streak.currentLoginStreak,
            longestLoginStreak = streak.longestLoginStreak
        )
        return CommandOutcome.Silent
    }

    suspend fun createPause(audience: Audience, from: String, to: String): CommandOutcome {
        val startDate = parseDate(from)
        val endDate = parseDate(to)

        if (startDate == null || endDate == null) {
            return failure(audience.translate("playtime.pause.invalid-date"))
        }
        if (endDate.isBefore(startDate)) return failure(audience.translate("playtime.pause.end-before-start"))

        audience.sendStreakPauseCreated(PlaytimeStreakService.createStreakPause(startDate, endDate))
        return CommandOutcome.Silent
    }

    suspend fun deletePause(audience: Audience, id: Long): CommandOutcome {
        if (!PlaytimeStreakService.deleteStreakPause(id)) {
            return failure(audience.translate("playtime.pause.not-found", "id" to id.toString()))
        }

        audience.sendStreakPauseDeleted(id)
        return CommandOutcome.Silent
    }

    suspend fun listPauses(audience: Audience): CommandOutcome {
        val pauses = PlaytimeStreakService.loadStreakPauses()
        if (pauses.isEmpty()) return reply(audience.translate("playtime.pause.list-empty"))

        audience.sendStreakPauseList(pauses)
        return CommandOutcome.Silent
    }

    private const val PLAYER_NOT_FOUND_KEY = "common.command.player-not-found"
}
