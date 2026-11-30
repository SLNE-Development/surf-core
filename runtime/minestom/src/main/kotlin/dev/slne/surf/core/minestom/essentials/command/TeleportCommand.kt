package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.api.minestom.command.argument.Rotation
import dev.slne.surf.api.minestom.command.dsl.anyExecutor
import dev.slne.surf.api.minestom.command.dsl.commandTree
import dev.slne.surf.api.minestom.command.dsl.entitiesArgument
import dev.slne.surf.api.minestom.command.dsl.entityArgument
import dev.slne.surf.api.minestom.command.dsl.literalArgument
import dev.slne.surf.api.minestom.command.dsl.locationArgument
import dev.slne.surf.api.minestom.command.dsl.multiLiteralArgument
import dev.slne.surf.api.minestom.command.dsl.rotationArgument
import dev.slne.surf.core.core.common.permission.CorePermissions
import dev.slne.surf.core.minestom.essentials.service.teleportTracked
import dev.slne.surf.core.minestom.essentials.util.checkTargetCap
import dev.slne.surf.core.minestom.essentials.util.requirePlayer
import dev.slne.surf.core.minestom.essentials.util.variableEntity
import net.minestom.server.command.CommandSender
import net.minestom.server.coordinate.Point
import net.minestom.server.coordinate.Pos
import net.minestom.server.coordinate.Vec
import net.minestom.server.entity.Entity
import net.minestom.server.entity.Player
import net.minestom.server.instance.Instance

private const val MAX_TELEPORT_ENTITIES = 10

/**
 * `/teleport` (`/tp`) after the vanilla 26.3 tree. Teleports within this server; the teleported
 * entities keep their rotation unless `<rotation>` or `facing` is given.
 */
fun teleportCommand() = commandTree("teleport") {
    withAliases("tp")
    withPermission(CorePermissions.Essentials.TELEPORT_COMMAND)

    entityArgument("destination") {
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            val destination: Entity = args.get("destination")
            teleportToEntity(player, destination)

            player.sendText {
                appendSuccessPrefix()
                success("Du wurdest zu ")
                variableEntity(destination)
                success(" teleportiert.")
            }
        }
    }

    locationArgument("location") {
        anyExecutor { sender, args ->
            val player = sender.requirePlayer()
            val location: Vec = args.get("location")
            teleportToLocation(player, player.instance ?: return@anyExecutor, location, null)

            player.sendText {
                appendSuccessPrefix()
                success("Du wurdest zu ")
                variableValue(location.format())
                success(" teleportiert.")
            }
        }
    }

    entitiesArgument("targets") {
        withPermission(CorePermissions.Essentials.TELEPORT_COMMAND_OTHERS)

        entityArgument("destination") {
            anyExecutor { sender, args ->
                val targets: List<Entity> = args.get("targets")
                val destination: Entity = args.get("destination")
                checkTargetCap(sender, targets, MAX_TELEPORT_ENTITIES, CorePermissions.Essentials.TELEPORT_COMMAND_MANY, "teleportieren")

                targets.forEach { teleportToEntity(it, destination) }

                sender.sendText {
                    appendSuccessPrefix()
                    if (targets.size == 1) {
                        variableEntity(targets.first())
                        success(" wurde zu ")
                    } else {
                        variableValue(targets.size.toString())
                        success(" Entitäten wurden zu ")
                    }
                    variableEntity(destination)
                    success(" teleportiert.")
                }
            }
        }

        locationArgument("location") {
            anyExecutor { sender, args -> teleportTargets(sender, args.get("targets"), args.get("location")) { null } }

            rotationArgument("rotation") {
                anyExecutor { sender, args ->
                    val rotation: Rotation = args.get("rotation")
                    teleportTargets(sender, args.get("targets"), args.get("location")) { rotation.yaw to rotation.pitch }
                }
            }

            literalArgument("facing") {
                locationArgument("facingLocation") {
                    anyExecutor { sender, args ->
                        val location: Vec = args.get("location")
                        val facing: Vec = args.get("facingLocation")
                        teleportTargets(sender, args.get("targets"), location) { entity -> facingRotation(entity, location, facing) }
                    }
                }

                literalArgument("entity") {
                    entityArgument("facingEntity") {
                        anyExecutor { sender, args -> teleportFacingEntity(sender, args, eyes = false) }

                        multiLiteralArgument("facingAnchor", "eyes", "feet") {
                            anyExecutor { sender, args ->
                                teleportFacingEntity(sender, args, eyes = args.get<String>("facingAnchor") == "eyes")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun teleportFacingEntity(sender: CommandSender, args: dev.slne.surf.api.minestom.command.executor.CommandArguments, eyes: Boolean) {
    val location: Vec = args.get("location")
    val facingEntity: Entity = args.get("facingEntity")
    val target = if (eyes) facingEntity.position.add(0.0, facingEntity.eyeHeight, 0.0) else facingEntity.position
    teleportTargets(sender, args.get("targets"), location) { entity -> facingRotation(entity, location, target) }
}

/** The yaw and pitch an [entity] standing at [location] needs to look at [target] with its eyes. */
private fun facingRotation(entity: Entity, location: Point, target: Point): Pair<Float, Float> {
    val eyes = Pos.fromPoint(location).add(0.0, entity.eyeHeight, 0.0)
    val looking = eyes.withLookAt(target)
    return looking.yaw() to looking.pitch()
}

private fun teleportTargets(
    sender: CommandSender,
    targets: List<Entity>,
    location: Vec,
    rotation: (Entity) -> Pair<Float, Float>?,
) {
    checkTargetCap(sender, targets, MAX_TELEPORT_ENTITIES, CorePermissions.Essentials.TELEPORT_COMMAND_MANY, "teleportieren")
    val instance = (sender as? Entity)?.instance ?: targets.first().instance ?: return

    targets.forEach { teleportToLocation(it, instance, location, rotation(it)) }

    sender.sendText {
        appendSuccessPrefix()
        if (targets.size == 1) {
            variableEntity(targets.first())
            success(" wurde zu ")
        } else {
            variableValue(targets.size.toString())
            success(" Entitäten wurden zu ")
        }
        variableValue(location.format())
        success(" teleportiert.")
    }

    targets.filterIsInstance<Player>().filter { it != sender }.forEach {
        it.sendText {
            appendSuccessPrefix()
            success("Du wurdest zu ")
            variableValue(location.format())
            success(" teleportiert.")
        }
    }
}

private fun teleportToEntity(entity: Entity, destination: Entity) {
    val instance = destination.instance ?: return
    teleportTracked(entity, instance, destination.position)
}

/** Keeps the entity's own rotation unless [rotation] is given, as vanilla does. */
private fun teleportToLocation(entity: Entity, instance: Instance, location: Point, rotation: Pair<Float, Float>?) {
    val (yaw, pitch) = rotation ?: (entity.position.yaw() to entity.position.pitch())
    teleportTracked(entity, instance, Pos(location.x(), location.y(), location.z(), yaw, pitch))
}

private fun Point.format() = "${blockX()}, ${blockY()}, ${blockZ()}"
