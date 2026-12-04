package dev.slne.surf.core.paper.essentials.command.minecraft

import dev.slne.surf.core.paper.command.visibleEntitySelectorArgumentOneEntity
import org.bukkit.Bukkit
import dev.slne.surf.core.paper.essentials.command.forEachOwned
import dev.slne.surf.core.paper.essentials.command.failTranslated
import dev.jorel.commandapi.kotlindsl.*
import dev.slne.surf.core.core.client.i18n.sendTranslated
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
    visibleEntitySelectorArgumentOneEntity("target") {
        anyExecutor { executor, args ->
            val target: Entity by args
            val rider = executor.commandSourceEntity()
                ?: executor.failTranslated("essentials.ride.entities-only")

            executor.forEachOwned(listOf(rider), { mount(executor, it, target, allowPlayerVehicle = true) }) { results ->
                if (results.any { it.second }) executor.sendTranslated("essentials.ride.riding", "vehicle" to target.name)
            }
        }

        literalArgument("mount") {
            visibleEntitySelectorArgumentOneEntity("vehicle") {
                anyExecutor { executor, args ->
                    val target: Entity by args
                    val vehicle: Entity by args

                    executor.forEachOwned(listOf(target), { mount(executor, it, vehicle, allowPlayerVehicle = false) }) { results ->
                        if (results.any { it.second }) {
                            executor.sendTranslated("essentials.ride.mounted", "rider" to target.name, "vehicle" to vehicle.name)
                        }
                    }
                }
            }
        }

        literalArgument("dismount") {
            anyExecutor { executor, args ->
                val target: Entity by args

                executor.forEachOwned(listOf(target), { it.leaveVehicle() }) { results ->
                    if (results.none { it.second }) executor.failTranslated("essentials.ride.not-riding", "rider" to target.name)
                    executor.sendTranslated("essentials.ride.dismounted", "rider" to target.name)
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
        when (problem) {
            RideMountProblem.ALREADY_RIDING -> {
                val current = rider.vehicle
                if (current != null) {
                    executor.sendTranslated("essentials.ride.already-riding", "rider" to rider.name, "vehicle" to current.name)
                } else {
                    executor.sendTranslated("essentials.ride.already-riding-unknown", "rider" to rider.name)
                }
            }

            RideMountProblem.VEHICLE_IS_PLAYER -> executor.sendTranslated("essentials.ride.vehicle-is-player")
            RideMountProblem.LOOP -> executor.sendTranslated("essentials.ride.loop")
            RideMountProblem.WRONG_DIMENSION -> executor.sendTranslated("essentials.ride.wrong-dimension")
        }
        return false
    }

    // Folia: an entity can only mount a vehicle of its own region, this runs on the rider's thread.
    if (!Bukkit.isOwnedByCurrentRegion(vehicle) || !vehicle.addPassenger(rider)) {
        executor.sendTranslated("essentials.ride.mount-failed", "rider" to rider.name, "vehicle" to vehicle.name)
        return false
    }
    return true
}
