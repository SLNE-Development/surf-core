package dev.slne.surf.core.velocity.clan.command

import dev.slne.surf.core.core.client.clan.command.ClanCommands
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.velocity.command.VelocityAdminAction
import dev.slne.surf.core.velocity.command.anyExecutorSuspend
import dev.slne.surf.core.velocity.command.reply

/** The actions of `/surfcorevelocity clan`. */
fun clanAdminActions() = listOf(
    VelocityAdminAction("reload", CorePermissions.Clan.ADMIN_RELOAD, "clan.admin.help.reload-proxy") {
        anyExecutorSuspend { sender, _ -> sender.reply(ClanCommands.reload(sender.language())) }
    },
)
