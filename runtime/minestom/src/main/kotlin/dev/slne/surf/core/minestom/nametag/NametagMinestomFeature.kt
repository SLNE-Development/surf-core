package dev.slne.surf.core.minestom.nametag

import dev.slne.surf.api.minestom.coroutine.minestomScope
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import dev.slne.surf.core.core.client.nametag.hook.ClanHook
import dev.slne.surf.core.core.client.nametag.hook.ContentCreatorHook
import dev.slne.surf.core.core.client.nametag.hook.LuckPermsHook
import dev.slne.surf.core.core.client.nametag.service.NametagService
import dev.slne.surf.core.minestom.MinestomFeature
import dev.slne.surf.core.minestom.hook.subscribeToLuckPermsUserChanges
import dev.slne.surf.core.minestom.nametag.command.nametagAdminActions
import dev.slne.surf.core.minestom.nametag.platform.MinestomNametagPlayer
import kotlinx.coroutines.launch
import net.minestom.server.entity.Player

/**
 * The former surf-nametag Minestom plugin. Clans and content creators are bundled in the same
 * plugin and set up before this feature.
 */
object NametagMinestomFeature : MinestomFeature {
    override val id = "nametag"

    private var luckPermsSubscription: AutoCloseable? = null

    override fun adminActions() = nametagAdminActions()

    override suspend fun onLoad() {
        NametagConfig.init()
    }

    /** Hooks are set up once Redis is connected, as on Paper. */
    override suspend fun onEnable() {
        luckPermsSubscription = subscribeToLuckPermsUserChanges(LuckPermsHook::updatePlayer)
        ClanHook.createListeners()
        ContentCreatorHook.registerListener()
    }

    override suspend fun onDisable() {
        luckPermsSubscription?.close()
        luckPermsSubscription = null
    }

    override fun onPlayerJoin(player: Player) {
        val nametagPlayer = MinestomNametagPlayer(player)

        minestomScope.launch {
            NametagService.handleJoin(nametagPlayer)
        }
    }

    override fun onPlayerQuit(player: Player) {
        val nametagPlayer = MinestomNametagPlayer(player)

        minestomScope.launch {
            NametagService.handleLeave(nametagPlayer)
        }
    }
}
