package dev.slne.surf.core.minestom.nametag.command

import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.nametag.command.NametagCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend

/** The actions of `/surfcore nametag`. */
fun nametagAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Nametag.ADMIN_RELOAD, NametagCommands.RELOAD_DESCRIPTION) {
        anyExecutorSuspend { sender, _ -> sender.sendMessage(NametagCommands.reload(sender.language())) }
    },
)
