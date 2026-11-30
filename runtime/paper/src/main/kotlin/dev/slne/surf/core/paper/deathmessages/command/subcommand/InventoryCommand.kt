package dev.slne.surf.core.paper.deathmessages.command.subcommand

import com.github.shynixn.mccoroutine.folia.entityDispatcher
import dev.jorel.commandapi.kotlindsl.subcommand
import dev.slne.surf.api.paper.inventory.framework.viewFrame
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.playerExecutorSuspend
import dev.slne.surf.core.paper.deathmessages.command.deathIdArgument
import dev.slne.surf.core.paper.deathmessages.command.findDeath
import dev.slne.surf.core.paper.deathmessages.gui.DeathHistoryView
import dev.slne.surf.core.paper.plugin
import kotlinx.coroutines.withContext

/** `/death inventory <deathId>`: the inventory the player had when they died. */
fun inventoryCommand() = subcommand("inventory") {
    withPermission(CorePermissions.DeathMessages.TEAM_DEATH_INVENTORY)
    deathIdArgument()

    playerExecutorSuspend { player, args ->
        val death = args.findDeath(player)

        withContext(plugin.entityDispatcher(player)) {
            viewFrame.open(DeathHistoryView::class.java, player, mapOf("death" to death))
        }
    }
}
