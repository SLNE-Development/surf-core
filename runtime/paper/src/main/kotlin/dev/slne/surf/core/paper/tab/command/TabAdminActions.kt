package dev.slne.surf.core.paper.tab.command

import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.tab.command.TabCommands
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.command.anyExecutorSuspend

/**
 * The actions of `/surfcore tab`.
 */
fun tabAdminActions() = listOf(
    PaperAdminAction("reload", CorePermissions.Tab.ADMIN_RELOAD, TabCommands.RELOAD_DESCRIPTION) {
        anyExecutorSuspend { sender, _ -> sender.sendMessage(TabCommands.reload(sender.language())) }
    },
)
