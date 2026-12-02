package dev.slne.surf.core.paper.join

import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.api.join.JoinRequirements
import dev.slne.surf.core.core.client.join.BackendJoinChecks
import dev.slne.surf.core.core.client.join.MaxPlayersRequirement
import dev.slne.surf.core.paper.PaperFeature
import org.bukkit.Bukkit

/**
 * The join gates of this server ([JoinRequirements]): answers the proxy's join checks for this
 * server and checks players the proxy did not check (standalone, or proxy check unanswered).
 *
 * Built-in requirements registered here: `whitelist` (the vanilla whitelist) and `max-players`.
 * `discord-link` comes from the discord-link feature, `restart` from essentials.
 */
object PaperJoinFeature : PaperFeature {
    override val name = "join"

    override suspend fun onLoad() {
        BackendJoinChecks.register()

        JoinRequirements.register(VanillaWhitelistRequirement.ID, VanillaWhitelistRequirement)
        JoinRequirements.register(
            MaxPlayersRequirement.ID,
            MaxPlayersRequirement(onlinePlayers = { Bukkit.getOnlinePlayers().size }, maxPlayers = Bukkit::getMaxPlayers),
        )
    }

    override suspend fun onEnable() {
        PaperJoinListener.register()
    }

    override suspend fun onDisable() {
        JoinRequirements.unregister(VanillaWhitelistRequirement.ID)
        JoinRequirements.unregister(MaxPlayersRequirement.ID)
    }

    override fun adminActions() = joinAdminActions()
}
