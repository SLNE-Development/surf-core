package dev.slne.surf.core.paper.essentials.command

import com.github.shynixn.mccoroutine.folia.launch
import com.github.shynixn.mccoroutine.folia.regionDispatcher
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.entitySelectorArgumentManyPlayers
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.plugin
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player

/** `/surfcore essentials strike <players>`: lets lightning strike the players. */
fun strikeAction() = PaperAdminAction(
    "strike",
    CorePermissions.Essentials.STRIKE_COMMAND,
    "Lässt Spieler vom Blitz treffen",
    "<players>",
) {
    entitySelectorArgumentManyPlayers("players", allowEmpty = false)

    anyExecutor { sender, args ->
        val players: Collection<Player> by args

        players.forEach {
            val location = it.location
            plugin.launch(plugin.regionDispatcher(location)) {
                location.world.spawnEntity(location, EntityType.LIGHTNING_BOLT)
            }
        }

        sender.sendText {
            appendSuccessPrefix()
            success("Du hast ")
            variableValue(players.size.toString())
            success(" Spieler vom Blitz treffen lassen.")
        }
    }
}
