package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.api.core.messages.adventure.sendText
import dev.slne.surf.core.core.common.permission.CorePermissions
import org.bukkit.command.CommandSender
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/** Why vanilla's `ride … mount` refuses to put a rider on a vehicle. */
internal enum class RideMountProblem { ALREADY_RIDING, VEHICLE_IS_PLAYER, LOOP, WRONG_DIMENSION }

/**
 * Vanilla's checks of `ride <target> mount <vehicle>` on a simple model: the rider must not ride
 * already, the vehicle must not be a player (unless [allowPlayerVehicle]), the vehicle must not
 * be the rider or one of its (indirect) passengers, and both must be in the same dimension.
 */
internal fun <T> checkRideMount(
    rider: T,
    vehicle: T,
    riderVehicle: T?,
    vehicleIsPlayer: Boolean,
    sameDimension: Boolean,
    passengersOf: (T) -> Collection<T>,
    allowPlayerVehicle: Boolean = false,
): RideMountProblem? = when {
    riderVehicle != null -> RideMountProblem.ALREADY_RIDING
    vehicleIsPlayer && !allowPlayerVehicle -> RideMountProblem.VEHICLE_IS_PLAYER
    vehicle in selfAndPassengers(rider, passengersOf) -> RideMountProblem.LOOP
    !sameDimension -> RideMountProblem.WRONG_DIMENSION
    else -> null
}

/** [root] and all its direct and indirect passengers. */
internal fun <T> selfAndPassengers(root: T, passengersOf: (T) -> Collection<T>): Set<T> {
    val seen = linkedSetOf<T>()
    val queue = ArrayDeque(listOf(root))
    while (queue.isNotEmpty()) {
        val next = queue.removeFirst()
        if (seen.add(next)) queue.addAll(passengersOf(next))
    }
    return seen
}

/**
 * `ride <target> mount <vehicle>` / `ride <target> dismount` like vanilla, plus `ride <target>`:
 * the source entity rides the target (riding players is allowed there).
 */
fun rideCommand() = commandTree("ride") {
    withPermission(CorePermissions.Essentials.RIDE_COMMAND)
    entitySelectorArgumentOneEntity("target") {
        anyExecutor { executor, args ->
            val target: Entity by args
            val rider = executor.commandSourceEntity()
            if (rider == null) {
                executor.sendText {
                    appendErrorPrefix()
                    error("Dieser Befehl kann so nur von einem Entity ausgeführt werden.")
                }
                return@anyExecutor
            }

            if (!mount(executor, rider, target, allowPlayerVehicle = true)) return@anyExecutor

            executor.sendText {
                appendSuccessPrefix()
                success("Du sitzt nun auf ")
                variableValue(target.name)
                success(".")
            }
        }

        literalArgument("mount") {
            entitySelectorArgumentOneEntity("vehicle") {
                anyExecutor { executor, args ->
                    val target: Entity by args
                    val vehicle: Entity by args

                    if (!mount(executor, target, vehicle, allowPlayerVehicle = false)) return@anyExecutor

                    executor.sendText {
                        appendSuccessPrefix()
                        success("Du hast ")
                        variableValue(target.name)
                        success(" auf ")
                        variableValue(vehicle.name)
                        success(" gesetzt.")
                    }
                }
            }
        }

        literalArgument("dismount") {
            anyExecutor { executor, args ->
                val target: Entity by args
                val vehicle = target.vehicle

                if (vehicle == null) {
                    executor.sendText {
                        appendErrorPrefix()
                        variableValue(target.name)
                        error(" sitzt auf keinem Fahrzeug.")
                    }
                    return@anyExecutor
                }

                vehicle.removePassenger(target)

                executor.sendText {
                    appendSuccessPrefix()
                    variableValue(target.name)
                    success(" wurde abgesetzt.")
                }
            }
        }
    }
}

/** Runs vanilla's checks and mounts [rider] on [vehicle]; reports a failure to [executor]. */
private fun mount(executor: CommandSender, rider: Entity, vehicle: Entity, allowPlayerVehicle: Boolean): Boolean {
    val problem = checkRideMount(
        rider = rider,
        vehicle = vehicle,
        riderVehicle = rider.vehicle,
        vehicleIsPlayer = vehicle is Player,
        sameDimension = rider.world == vehicle.world,
        passengersOf = Entity::getPassengers,
        allowPlayerVehicle = allowPlayerVehicle,
    )

    if (problem != null) {
        executor.sendText {
            appendErrorPrefix()
            when (problem) {
                RideMountProblem.ALREADY_RIDING -> {
                    variableValue(rider.name)
                    error(" sitzt bereits auf ")
                    variableValue(rider.vehicle?.name ?: "einem Fahrzeug")
                    error(".")
                }

                RideMountProblem.VEHICLE_IS_PLAYER -> error("Entities können nicht auf Spieler gesetzt werden.")
                RideMountProblem.LOOP -> error("Ein Entity kann nicht auf sich selbst oder einen seiner Passagiere gesetzt werden.")
                RideMountProblem.WRONG_DIMENSION -> error("Entities in verschiedenen Dimensionen können nicht aufeinander gesetzt werden.")
            }
        }
        return false
    }

    if (!vehicle.addPassenger(rider)) {
        executor.sendText {
            appendErrorPrefix()
            variableValue(rider.name)
            error(" kann nicht auf ")
            variableValue(vehicle.name)
            error(" gesetzt werden.")
        }
        return false
    }
    return true
}
