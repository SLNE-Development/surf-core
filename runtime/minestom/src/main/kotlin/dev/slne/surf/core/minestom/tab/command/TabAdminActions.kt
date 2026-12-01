package dev.slne.surf.core.minestom.tab.command

import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.tab.command.TabCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.command.MinestomAdminAction
import dev.slne.surf.core.minestom.command.anyExecutorSuspend

/** The actions of `/surfcore tab`. */
fun tabAdminActions() = listOf(
    MinestomAdminAction("reload", CorePermissions.Tab.ADMIN_RELOAD, TabCommands.RELOAD_DESCRIPTION) {
        anyExecutorSuspend { sender, _ -> sender.sendMessage(TabCommands.reload(sender.language())) }
    },
)
