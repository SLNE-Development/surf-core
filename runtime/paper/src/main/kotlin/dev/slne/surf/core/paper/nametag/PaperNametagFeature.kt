package dev.slne.surf.core.paper.nametag

import com.github.retrooper.packetevents.PacketEvents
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
import dev.slne.surf.core.paper.nametag.listener.ForeignTeamListener
import dev.slne.surf.core.paper.nametag.listener.NametagListener

/**
 * The former surf-nametag Paper plugin.
 *
 * Clans and content creators are bundled in the same plugin and enabled before this feature,
 * so their hooks are always registered.
 */
object PaperNametagFeature : PaperFeature {
    override val name = "nametag"

    override suspend fun onLoad() {
        NametagConfig.init()
    }

    override suspend fun onEnable() {
        NametagListener.register()
        PacketEvents.getAPI().eventManager.registerListener(ForeignTeamListener)

        subscribeToLuckPermsUserChanges(LuckPermsHook::updatePlayer)

        ClanHook.createListeners()
        ContentCreatorHook.registerListener()
    }

    override suspend fun onDisable() {
        PacketEvents.getAPI().eventManager.unregisterListener(ForeignTeamListener)
    }

    override fun adminActions() = listOf(
        PaperAdminAction("reload", CorePermissions.Nametag.ADMIN_RELOAD, NametagCommands.RELOAD_DESCRIPTION) {
            anyExecutorSuspend { sender, _ -> sender.sendMessage(NametagCommands.reload(sender.language())) }
        },
    )
}
