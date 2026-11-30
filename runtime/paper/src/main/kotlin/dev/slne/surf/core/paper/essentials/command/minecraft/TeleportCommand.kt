package dev.slne.surf.core.paper.essentials.command.minecraft

import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.EntitySelectorArgument
import dev.jorel.commandapi.kotlindsl.*
import dev.jorel.commandapi.wrappers.NativeProxyCommandSender
import dev.jorel.commandapi.wrappers.Rotation
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.core.client.command.CommandMessages
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.command.argumentError
import dev.slne.surf.core.paper.command.failCommand
import dev.slne.surf.core.paper.plugin
import dev.slne.surf.core.paper.transfer.TeleportManager
import io.papermc.paper.entity.TeleportFlag
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.player.PlayerTeleportEvent

private const val MAX_TELEPORT_ENTITIES = 10

/** Vanilla's default eye height factor of entities without an own eye height. */
private const val DEFAULT_EYE_HEIGHT_FACTOR = 0.85

/** The `<destination>` of `/tp`: an entity on this server, or the name of a player in the network. */
private sealed interface TeleportDestination {
    data class Local(val entity: Entity) : TeleportDestination
    data class Network(val name: String) : TeleportDestination
}

/**
 * A single entity like vanilla's `<destination>`. When the selector matches nothing on this server,
 * the raw input is kept as the name of a player who may be online on another server.
 */
@Suppress("UNCHECKED_CAST")
private class TeleportDestinationArgument(nodeName: String) :
    CustomArgument<TeleportDestination, Collection<*>>(
        EntitySelectorArgument.ManyEntities(nodeName, true) as Argument<Collection<*>>,
        { info ->
            val entities = info.currentInput()
            when {
                entities.size > 1 -> throw argumentError("Es ist nur eine Entität als Ziel erlaubt.")
                entities.size == 1 -> TeleportDestination.Local(entities.first() as Entity)
                info.input().startsWith("@") -> throw argumentError("Es wurde keine Entität gefunden.")
                else -> TeleportDestination.Network(info.input())
            }
        },
    ) {
    init {
        includeSuggestions(ArgumentSuggestions.stringCollection { info ->
            PlayerVisibility.network.onlinePlayerNames(info.sender.asPlayerViewer(), info.currentArg.orEmpty())
        })
    }
}

/**
 * `/teleport` (`/tp`) after the vanilla 26.3 tree, for any source (console, command blocks,
 * `execute as … run tp …` teleports the executing entity). Additions: `<location> <world>`, the
 * entity cap ([CorePermissions.Essentials.TELEPORT_COMMAND_MANY]) and network-wide `<destination>`
 * players.
 */
fun teleportCommand() = commandTree("teleport") {
    withPermission(CorePermissions.Essentials.TELEPORT_COMMAND)
    withAliases("tp")

    locationArgument("location") {
        nativeExecutor { sender, args ->
            val location: Location by args
            val self = sender.sourceEntity()

            teleportToLocation(sender, listOf(self), location, null, null)

            sender.sendText {
                appendSuccessPrefix()
                success("Du wurdest zu ")
                variableValue(location.formatBlock())
                success(" teleportiert.")
            }
        }

        worldArgument("world") {
            nativeExecutor { sender, args ->
                val location: Location by args
                val world: World by args
                val self = sender.sourceEntity()

                teleportToLocation(sender, listOf(self), location.clone().apply { this.world = world }, null, null)

                sender.sendText {
                    appendSuccessPrefix()
                    success("Du wurdest zu ")
                    variableValue("${location.formatBlock()} in Welt ${world.name}")
                    success(" teleportiert.")
                }
            }
        }
    }

    argument(TeleportDestinationArgument("destination")) {
        nativeExecutor { sender, args ->
            val self = sender.sourceEntity()

            when (val destination = args["destination"] as TeleportDestination) {
                is TeleportDestination.Local -> {
                    teleportToEntity(listOf(self), destination.entity)

                    sender.sendText {
                        appendSuccessPrefix()
                        success("Du wurdest zu ")
                        variableValue(destination.entity.name)
                        success(" teleportiert.")
                    }
                }

                is TeleportDestination.Network -> {
                    val player = self as? Player ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)
                    val target = PlayerVisibility.network.findOnlinePlayer(sender.caller.asPlayerViewer(), destination.name)
                        ?: failCommand(CommandMessages.PLAYER_NOT_FOUND)

                    plugin.launch { TeleportManager.teleport(player, target) }
                }
            }
        }
    }

    entitySelectorArgumentManyEntities("targets", allowEmpty = false) {
        withPermission(CorePermissions.Essentials.TELEPORT_COMMAND_OTHERS)

        entitySelectorArgumentOneEntity("destination") {
            nativeExecutor { sender, args ->
                val targets: Collection<Entity> by args
                val destination: Entity by args

                checkTeleportCap(sender, targets)
                teleportToEntity(targets, destination)

                sender.sendText {
                    appendSuccessPrefix()
                    if (targets.size == 1) {
                        variableValue(targets.first().name)
                        success(" wurde zu ")
                    } else {
                        variableValue(targets.size.toString())
                        success(" Entitäten wurden zu ")
                    }
                    variableValue(destination.name)
                    success(" teleportiert.")
                }
            }
        }

        locationArgument("location") {
            nativeExecutor { sender, args ->
                teleportTargetsToLocation(sender, args["targets"].entities(), args["location"] as Location, null, null)
            }

            rotationArgument("rotation") {
                nativeExecutor { sender, args ->
                    val rotation = args["rotation"] as Rotation
                    teleportTargetsToLocation(
                        sender,
                        args["targets"].entities(),
                        args["location"] as Location,
                        TeleportRotation(rotation.yaw, rotation.pitch),
                        null,
                    )
                }
            }

            literalArgument("facing") {
                locationArgument("facingLocation") {
                    nativeExecutor { sender, args ->
                        teleportTargetsToLocation(
                            sender,
                            args["targets"].entities(),
                            args["location"] as Location,
                            null,
                            args["facingLocation"] as Location,
                        )
                    }
                }

                literalArgument("entity") {
                    entitySelectorArgumentOneEntity("facingEntity") {
                        nativeExecutor { sender, args ->
                            val facingEntity = args["facingEntity"] as Entity
                            teleportTargetsToLocation(
                                sender,
                                args["targets"].entities(),
                                args["location"] as Location,
                                null,
                                facingEntity.anchor(eyes = false),
                            )
                        }

                        multiLiteralArgument("facingAnchor", "eyes", "feet") {
                            nativeExecutor { sender, args ->
                                val facingEntity = args["facingEntity"] as Entity
                                teleportTargetsToLocation(
                                    sender,
                                    args["targets"].entities(),
                                    args["location"] as Location,
                                    null,
                                    facingEntity.anchor(eyes = args["facingAnchor"] == "eyes"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Suppress("UNCHECKED_CAST")
private fun Any?.entities(): Collection<Entity> = this as Collection<Entity>

/** The entity executing the command (`execute as …` included), or the command fails. */
private fun NativeProxyCommandSender.sourceEntity(): Entity =
    callee as? Entity ?: failCommand("Dieser Befehl kann nur von einer Entität ausgeführt werden.")

/** The permission check of the source, which is the caller for `execute as … run`. */
private val NativeProxyCommandSender.permissionHolder: CommandSender get() = caller

private fun Location.formatBlock() = "$blockX, $blockY, $blockZ"

/** The feet or eye position of this entity, where `facing entity` looks at. */
private fun Entity.anchor(eyes: Boolean): Location = when {
    !eyes -> location
    this is LivingEntity -> eyeLocation
    else -> location.add(0.0, height * DEFAULT_EYE_HEIGHT_FACTOR, 0.0)
}

private fun checkTeleportCap(sender: NativeProxyCommandSender, targets: Collection<Entity>) {
    if (targets.size > MAX_TELEPORT_ENTITIES &&
        !sender.permissionHolder.hasPermission(CorePermissions.Essentials.TELEPORT_COMMAND_MANY)
    ) {
        failCommand("Du kannst maximal $MAX_TELEPORT_ENTITIES Entitäten auf einmal teleportieren.")
    }
}

private fun teleport(entity: Entity, destination: Location) {
    entity.teleportAsync(
        destination,
        PlayerTeleportEvent.TeleportCause.COMMAND,
        TeleportFlag.EntityState.RETAIN_PASSENGERS,
    )
}

/** Vanilla `teleportToEntity`: position and rotation of the destination. */
private fun teleportToEntity(targets: Collection<Entity>, destination: Entity) {
    val location = destination.location
    targets.forEach { teleport(it, location.clone()) }
}

/**
 * Vanilla `teleportToPos`: [location] is already resolved against the source; without [rotation]
 * every target keeps its own rotation, [facing] looks from the target's feet.
 */
private fun teleportToLocation(
    sender: NativeProxyCommandSender,
    targets: Collection<Entity>,
    location: Location,
    rotation: TeleportRotation?,
    facing: Location?,
) {
    if (!isInVanillaSpawnableBounds(location.x, location.y, location.z)) {
        failCommand("Ungültige Position für eine Teleportation.")
    }
    val world = location.world ?: sender.world
    val facingPoint = facing?.let { Triple(it.x, it.y, it.z) }

    targets.forEach { entity ->
        val resolved = resolveTeleportRotation(
            TeleportRotation(entity.yaw, entity.pitch),
            rotation,
            location.x, location.y, location.z,
            facingPoint,
        )
        teleport(entity, Location(world, location.x, location.y, location.z, resolved.yaw, resolved.pitch))
    }
}

private fun teleportTargetsToLocation(
    sender: NativeProxyCommandSender,
    targets: Collection<Entity>,
    location: Location,
    rotation: TeleportRotation?,
    facing: Location?,
) {
    checkTeleportCap(sender, targets)
    teleportToLocation(sender, targets, location, rotation, facing)

    sender.sendText {
        appendSuccessPrefix()
        if (targets.size == 1) {
            variableValue(targets.first().name)
            success(" wurde zu ")
        } else {
            variableValue(targets.size.toString())
            success(" Entitäten wurden zu ")
        }
        variableValue(location.formatBlock())
        success(" teleportiert.")
    }

    targets.forEach {
        it.sendText {
            appendSuccessPrefix()
            success("Du wurdest zu ")
            variableValue(location.formatBlock())
            success(" teleportiert.")
        }
    }
}
