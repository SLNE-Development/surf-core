package dev.slne.surf.core.paper.tab.command

import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.tab.command.reloadTablist
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import kotlin.system.measureTimeMillis

/**
 * The actions of `/surfcore tab`.
 */
fun tabAdminActions() = listOf(
    PaperAdminAction("reload", CorePermissions.Tab.ADMIN_RELOAD, "Lädt die Tablist-Konfiguration neu") {
        anyExecutor { sender, _ ->
            val millis = measureTimeMillis { reloadTablist() }
            sender.sendMessage(CommandMessages.configReloaded("tab", millis))
        }
    },
)
