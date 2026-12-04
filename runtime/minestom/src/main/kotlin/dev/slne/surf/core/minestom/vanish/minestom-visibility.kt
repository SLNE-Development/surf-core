package dev.slne.surf.core.minestom.vanish

import dev.slne.surf.core.api.minestom.util.asPlayerViewer
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import java.util.*
import net.minestom.server.command.CommandSender

/**
 * Whether this sender may see the player identified by [target] right now: the network-wide rule
 * of [PlayerVisibility.canSee] (always for a player who is not vanished). [MinestomVanishVisibility]
 * applies it to entities, the tab list and nametags.
 */
fun CommandSender.maySee(target: UUID): Boolean = PlayerVisibility.network.canSee(asPlayerViewer(), target)
