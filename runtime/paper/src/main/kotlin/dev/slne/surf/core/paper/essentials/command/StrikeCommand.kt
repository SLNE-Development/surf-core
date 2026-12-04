package dev.slne.surf.core.paper.essentials.command

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyPlayers
import com.github.shynixn.mccoroutine.folia.launch
import com.github.shynixn.mccoroutine.folia.regionDispatcher
import dev.jorel.commandapi.kotlindsl.anyExecutor
import dev.jorel.commandapi.kotlindsl.getValue
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.PaperAdminAction
import dev.slne.surf.core.paper.plugin
import org.bukkit.entity.EntityType
import org.bukkit.entity.Player

/** `/surfcore essentials strike <players>`: lets lightning strike the players. */
fun strikeAction() = PaperAdminAction(
    "strike",
    CorePermissions.Essentials.STRIKE_COMMAND,
    "essentials.admin.help.strike",
    "<players>",
) {
    visibleEntitySelectorArgumentManyPlayers("players", allowEmpty = false)

    anyExecutor { sender, args ->
        val players: Collection<Player> by args

        players.forEach {
            val location = it.location
            plugin.launch(plugin.regionDispatcher(location)) {
                location.world.spawnEntity(location, EntityType.LIGHTNING_BOLT)
            }
        }

        sender.sendTranslated("essentials.strike.struck", "count" to players.size)
    }
}
