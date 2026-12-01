package dev.slne.surf.core.core.client.friends.command

import dev.slne.surf.core.core.client.command.CommandOutcome
import dev.slne.surf.core.core.client.command.failure
import dev.slne.surf.core.core.client.command.reply
import dev.slne.surf.core.core.client.friends.rpc.friendsRpcService
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import java.util.*

/**
 * The admin actions of `/surfcore friends` every platform runs. Every answer is rendered in the
 * sender's language.
 */
object FriendAdminCommands {
    /** The description of `/surfcore friends cooldown clear <player> [target]` (a translation key). */
    const val COOLDOWN_CLEAR_DESCRIPTION = "friends.admin.help.cooldown-clear"
    const val COOLDOWN_CLEAR_ARGUMENTS = "clear <player> [target]"

    /**
     * Deletes the friend request cooldowns of [player] (named [playerName]), only the one towards
     * [target] (named [targetName]) if given; answers in [language].
     */
    suspend fun clearCooldowns(
        player: UUID,
        playerName: String,
        target: UUID?,
        targetName: String?,
        language: String,
    ): CommandOutcome {
        if (player == target) return failure(SurfTranslations.translate(language, "friends.admin.cooldown.self"))

        val deleted = friendsRpcService.deleteFriendRequestCooldowns(player, target)

        return cooldownsCleared(deleted, playerName, targetName, language)
    }

    /** The answer in [language] to deleting [deleted] cooldowns of [playerName] (towards [targetName]). */
    fun cooldownsCleared(deleted: Int, playerName: String, targetName: String?, language: String): CommandOutcome {
        val towards = if (targetName != null) "-towards" else ""
        val key = if (deleted == 0) "friends.admin.cooldown.none$towards" else "friends.admin.cooldown.cleared$towards"

        return reply(
            SurfTranslations.translate(language, key, "count" to deleted, "player" to playerName, "target" to targetName)
        )
    }
}
