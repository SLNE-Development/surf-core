package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visible
import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentManyEntities
import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOneEntity
import com.github.shynixn.mccoroutine.folia.launch
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.EntitySelectorArgument
import dev.jorel.commandapi.kotlindsl.*
import dev.jorel.commandapi.wrappers.NativeProxyCommandSender
import dev.jorel.commandapi.wrappers.Rotation
import dev.slne.surf.core.api.paper.util.asPlayerViewer
import dev.slne.surf.core.core.client.command.runServiceAction
import dev.slne.surf.core.core.client.i18n.language
import dev.slne.surf.core.core.client.i18n.sendTranslated
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.core.client.vanish.PlayerVisibility
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.paper.essentials.command.TargetNoun
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.slne.surf.core.paper.essentials.command.targetPlaceholders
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
            // Players the sender may not see (vanish) leave the pool before the selector's sort
            // and limit decide, so `@r` and `@p` pick a visible player.
            val entities = visible(info, info.currentInput().filterIsInstance<Entity>(), Entity::class.java)
            when {
                entities.size > 1 -> throw argumentError(info.sender(), "essentials.teleport.one-destination")
                entities.size == 1 -> TeleportDestination.Local(entities.first())
                info.input().startsWith("@") -> throw argumentError(info.sender(), "essentials.teleport.no-entity")
                else -> TeleportDestination.Network(info.input())
            }
        },
    ) {
    init {
        // Replaced, not included: included suggestions make CommandAPI ask the vanilla entity type,
        // which throws on 26.4 unless the CommandAPI build converts the context ("Invalid context").
        replaceSuggestions(ArgumentSuggestions.stringCollection { info ->
            val input = info.currentArg.orEmpty()
            selectorSuggestions(input, info.sender.hasPermission(SELECTOR_PERMISSION)) +
                PlayerVisibility.network.onlinePlayerNames(info.sender.asPlayerViewer(), input)
        })
    }
}

/** The plain entity selectors; their options (`@e[type=…]`) are only completed by vanilla. */
private val SELECTORS = listOf("@a", "@e", "@n", "@p", "@r", "@s")

/** Paper's node for using entity selectors (operators hold it). */
private const val SELECTOR_PERMISSION = "minecraft.command.selector"

/** The selectors starting with [input] (ignoring case), for a sender [allowed] to use selectors. */
internal fun selectorSuggestions(input: String, allowed: Boolean): List<String> =
    if (!allowed) emptyList() else SELECTORS.filter { it.startsWith(input, ignoreCase = true) }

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

            sender.sendTranslated("essentials.teleport.teleported", "destination" to location.formatBlock())
        }

        worldArgument("world") {
            nativeExecutor { sender, args ->
                val location: Location by args
                val world: World by args
                val self = sender.sourceEntity()

                teleportToLocation(sender, listOf(self), location.clone().apply { this.world = world }, null, null)

                sender.sendTranslated(
                    "essentials.teleport.teleported-world",
                    "destination" to location.formatBlock(),
                    "world" to world.name,
                )
            }
        }
    }

    argument(TeleportDestinationArgument("destination")) {
        nativeExecutor { sender, args ->
            val self = sender.sourceEntity()

            when (val destination = args["destination"] as TeleportDestination) {
                is TeleportDestination.Local -> {
                    teleportToEntity(listOf(self), destination.entity)

                    sender.sendTranslated("essentials.teleport.teleported", "destination" to destination.entity.name)
                }

                is TeleportDestination.Network -> {
                    val player = self as? Player ?: sender.failTranslated("common.command.player-not-found")
                    val target = PlayerVisibility.network.findOnlinePlayer(sender.caller.asPlayerViewer(), destination.name)
                        ?: sender.failTranslated("common.command.player-not-found")

                    // NetworkCommands answers the player; an unreachable microservice is reported too.
                    plugin.launch { runServiceAction(player) { TeleportManager.teleport(player, target) } }
                }
            }
        }
    }

    visibleEntitySelectorArgumentManyEntities("targets", allowEmpty = false) {
        withPermission(CorePermissions.Essentials.TELEPORT_COMMAND_OTHERS)

        visibleEntitySelectorArgumentOneEntity("destination") {
            nativeExecutor { sender, args ->
                val targets: Collection<Entity> by args
                val destination: Entity by args

                checkTeleportCap(sender, targets)
                teleportToEntity(targets, destination)

                sender.sendTeleportSummary(targets, destination.name)
                targets.forEach { it.sendTranslated("essentials.teleport.teleported", "destination" to destination.name) }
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
                    visibleEntitySelectorArgumentOneEntity("facingEntity") {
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
    callee as? Entity ?: failTranslated("essentials.teleport.entities-only")

/** Rejects the input of a [CustomArgument] with [key], rendered in the language of [sender]. */
private fun argumentError(sender: CommandSender, key: String): CustomArgument.CustomArgumentException =
    CustomArgument.CustomArgumentException.fromAdventureComponent(sender.translate(key))

/** "`<targets>` wurde(n) zu `<destination>` teleportiert." to the sender. */
private fun CommandSender.sendTeleportSummary(targets: Collection<Entity>, destination: String) =
    sendTranslated(
        "essentials.teleport.summary",
        *targetPlaceholders(language(), targets, TargetNoun.ENTITIES),
        "destination" to destination,
    )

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
        sender.failTranslated("essentials.teleport.too-many", "max" to MAX_TELEPORT_ENTITIES)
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
        sender.failTranslated("essentials.teleport.invalid-position")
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

    sender.sendTeleportSummary(targets, location.formatBlock())

    targets.forEach {
        it.sendTranslated("essentials.teleport.teleported", "destination" to location.formatBlock())
    }
}
