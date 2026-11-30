package dev.slne.surf.core.paper.join

import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
import dev.slne.surf.core.core.client.join.language
import dev.slne.surf.core.core.client.join.translatedDisconnectMessage
import net.kyori.adventure.text.Component
import org.bukkit.Bukkit

/**
 * The `whitelist` join gate: the vanilla whitelist (`/whitelist on`), checked before the player is
 * connected, so the proxy can refuse the connection instead of the server kicking them. Operators
 * pass, as in vanilla.
 */
object VanillaWhitelistRequirement : JoinRequirement {
    const val ID = "whitelist"

    override suspend fun check(attempt: JoinAttempt): Component? {
        if (!Bukkit.hasWhitelist()) {
            return null
        }

        val player = Bukkit.getOfflinePlayer(attempt.uuid)
        if (player.isWhitelisted || player.isOp) {
            return null
        }

        return translatedDisconnectMessage(
            attempt.language(),
            "join.whitelist.title",
            "join.whitelist.reason",
            "join.whitelist.footer",
        )
    }
}
