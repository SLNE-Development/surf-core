package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.commandAPICommand
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.PlayerDeathEvent

/** `/suicide [players]` */
fun suicideCommand() = commandAPICommand("suicide") {
    withPermission(CorePermissions.Essentials.SUICIDE_COMMAND)
    visibleEntitySelectorArgumentManyPlayers("players", allowEmpty = false, optional = true) {
        withPermission(CorePermissions.Essentials.SUICIDE_COMMAND_OTHERS)
    }

    anyExecutor { sender, args ->
        val players = args.playersOrSelf(sender)
        val self = sender.targetsOnlySelf(players)

        for (player in players) {
            player.runOwned(::kill)

            if (self) {
                player.sendTranslated("essentials.suicide.self")
            } else {
                player.sendTranslated("essentials.suicide.target", "sender" to sender.name)
            }
        }

        sender.sendTargetSummary(players, "essentials.suicide.summary")
    }
}

/** Players dying through `/suicide` right now; see [SuicideDeathListener]. */
private val suicides = ConcurrentHashMap.newKeySet<UUID>()

/**
 * Kills [player]. The inventory and experience are lost through the death itself (no drops), so
 * a death another plugin prevents costs nothing.
 */
private fun kill(player: Player) {
    suicides += player.uniqueId
    try {
        // Bukkit runs the death (and its PlayerDeathEvent) right inside the setter.
        player.health = 0.0
    } finally {
        suicides -= player.uniqueId
    }
    player.sendHealthUpdate()
}

/** Takes inventory and experience of a `/suicide` death without dropping them. */
object SuicideDeathListener : Listener {
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onDeath(event: PlayerDeathEvent) {
        if (event.player.uniqueId !in suicides) return
        event.keepInventory = false
        event.drops.clear()
        event.keepLevel = false
        event.droppedExp = 0
        event.newExp = 0
        event.newLevel = 0
        event.newTotalExp = 0
    }
}
