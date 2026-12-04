package dev.slne.surf.core.minestom.essentials.service

import java.util.*
import java.util.concurrent.ConcurrentHashMap
import net.minestom.server.MinecraftServer
import net.minestom.server.coordinate.Pos
import net.minestom.server.entity.Entity
import net.minestom.server.entity.GameMode
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance

/** Players made invulnerable with `/surfcore essentials god`; kept until they leave the server. */
object GodService {
    private val gods = ConcurrentHashMap.newKeySet<UUID>()

    fun isGod(uuid: UUID) = uuid in gods

    /** Switches god mode of [uuid] and returns whether it is now on. */
    fun toggle(uuid: UUID): Boolean = if (gods.remove(uuid)) false else gods.add(uuid)

    fun forget(uuid: UUID) {
        gods.remove(uuid)
    }
}

/** The location a player was at before their last teleport or death, for `/back`. */
object LastLocationService {
    data class LastLocation(val instance: UUID, val position: Pos)

    private val locations = ConcurrentHashMap<UUID, LastLocation>()

    fun remember(player: Player) {
        val instance = player.instance ?: return
        locations[player.uuid] = LastLocation(instance.uuid, player.position)
    }

    /** The last location of [uuid] if its instance still exists. */
    fun lastLocation(uuid: UUID): Pair<Instance, Pos>? {
        val location = locations[uuid] ?: return null
        val instance = MinecraftServer.getInstanceManager().getInstance(location.instance) ?: return null
        return instance to location.position
    }

    fun forget(uuid: UUID) {
        locations.remove(uuid)
    }
}

/**
 * Whom each player spectates through `/spectate` (Minestom does not expose the camera target) and
 * the game mode they had before, which [stop] gives back.
 */
object SpectateService {
    private val targets = ConcurrentHashMap<UUID, Entity>()
    private val previousModes = ConcurrentHashMap<UUID, GameMode>()

    /**
     * Switches [player] to spectator mode and spectates [target]. The mode they have is remembered
     * unless they are in spectator mode already (the next target keeps the one from before); a mode
     * remembered earlier is stale once their mode was changed since, so it is replaced.
     */
    fun start(player: Player, target: Entity) {
        if (player.gameMode != GameMode.SPECTATOR) previousModes[player.uuid] = player.gameMode
        player.gameMode = GameMode.SPECTATOR
        targets[player.uuid] = target
        player.spectate(target)
    }

    /** Stops spectating and returns the former target, `null` when [player] spectated nobody. */
    fun stop(player: Player): Entity? {
        val target = targets.remove(player.uuid) ?: return null
        player.stopSpectating()
        previousModes.remove(player.uuid)?.let { if (player.gameMode == GameMode.SPECTATOR) player.gameMode = it }
        return target
    }

    fun forget(uuid: UUID) {
        targets.remove(uuid)
        previousModes.remove(uuid)
    }
}

/**
 * Teleports [entity] to [position] in [instance], changing the instance when needed. Players
 * remember where they were for `/back`, as essentials does for command teleports on Paper.
 */
fun teleportTracked(entity: Entity, instance: Instance, position: Pos) {
    if (entity is Player) LastLocationService.remember(entity)

    if (entity.instance == instance) {
        entity.teleport(position)
    } else {
        entity.setInstance(instance, position)
    }
}
