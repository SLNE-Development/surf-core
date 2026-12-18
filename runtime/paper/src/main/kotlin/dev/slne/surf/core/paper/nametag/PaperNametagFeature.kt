package dev.slne.surf.core.paper.nametag

import dev.slne.surf.api.paper.event.register
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.nametag.command.NametagCommands
import dev.slne.surf.core.core.client.nametag.config.NametagConfig
import dev.slne.surf.core.core.client.nametag.hook.ClanHook
import dev.slne.surf.core.core.client.nametag.hook.ContentCreatorHook
import dev.slne.surf.core.core.client.nametag.hook.LuckPermsHook
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.PaperFeature
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend
import dev.slne.surf.core.paper.hook.subscribeToLuckPermsUserChanges
import dev.slne.surf.core.paper.nametag.listener.NametagListener
import dev.slne.surf.core.paper.nametag.platform.PaperNametagPlayer
import dev.slne.surf.core.paper.nametag.platform.nametagLane
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.core.client.nametag.service.NametagService
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

/**
 * The former surf-nametag Paper plugin.
 *
 * Clans and content creators are bundled in the same plugin and enabled before this feature,
 * so their hooks are always registered.
 */
object PaperNametagFeature : PaperFeature {
    override val name = "nametag"

    private var luckPermsSubscription: AutoCloseable? = null

    override suspend fun onLoad() {
        NametagConfig.init()
    }

    override suspend fun onEnable() {
        NametagListener.register()

        luckPermsSubscription = subscribeToLuckPermsUserChanges(LuckPermsHook::updatePlayer)

        ClanHook.createListeners()
        ContentCreatorHook.registerListener()
    }

    override suspend fun onDisable() {
        luckPermsSubscription?.close()
        luckPermsSubscription = null
    }

    /** After the core verified the session, like every feature hook (and as on Minestom). */
    override fun onPlayerJoin(event: PlayerJoinEvent) {
        val player = PaperNametagPlayer(event.player)
        nametagLane.launch(plugin) { NametagService.handleJoin(player) }
    }

    override fun onPlayerQuit(event: PlayerQuitEvent) {
        val player = PaperNametagPlayer(event.player)
        nametagLane.launch(plugin) { NametagService.handleLeave(player) }
    }

    override fun adminActions() = listOf(
        PaperAdminAction("reload", CorePermissions.Nametag.ADMIN_RELOAD, NametagCommands.RELOAD_DESCRIPTION) {
            anyExecutorSuspend { sender, _ -> sender.sendMessage(NametagCommands.reload(sender.language())) }
        },
    )
}
