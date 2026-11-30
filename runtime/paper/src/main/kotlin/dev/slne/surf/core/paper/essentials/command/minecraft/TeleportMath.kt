package dev.slne.surf.core.paper.essentials.command.minecraft

import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.sqrt

/*
 * Pure position and rotation math of the vanilla teleport, summon and setworldspawn commands.
 */

/** A yaw/pitch pair in degrees, as Bukkit's [org.bukkit.Location] stores it. */
data class TeleportRotation(val yaw: Float, val pitch: Float)

private const val HORIZONTAL_LIMIT = 30_000_000
private const val VERTICAL_LIMIT = 20_000_000

/**
 * Vanilla's `Level.isInSpawnableBounds(BlockPos.containing(x, y, z))`: the block holding the point
 * must lie within -30,000,000 ≤ x, z < 30,000,000 and -20,000,000 ≤ y < 20,000,000.
 */
fun isInVanillaSpawnableBounds(x: Double, y: Double, z: Double): Boolean {
    if (x.isNaN() || y.isNaN() || z.isNaN()) return false
    val blockX = floor(x)
    val blockY = floor(y)
    val blockZ = floor(z)
    return blockX >= -HORIZONTAL_LIMIT && blockX < HORIZONTAL_LIMIT &&
            blockZ >= -HORIZONTAL_LIMIT && blockZ < HORIZONTAL_LIMIT &&
            blockY >= -VERTICAL_LIMIT && blockY < VERTICAL_LIMIT
}

/** Vanilla's `Mth.wrapDegrees`: the angle in [-180, 180). */
fun wrapTeleportDegrees(degrees: Float): Float {
    var wrapped = degrees % 360.0f
    if (wrapped >= 180.0f) wrapped -= 360.0f
    if (wrapped < -180.0f) wrapped += 360.0f
    return wrapped
}

/**
 * The rotation that looks from ([fromX], [fromY], [fromZ]) at ([toX], [toY], [toZ]), as vanilla's
 * `Entity.lookAt` computes it.
 */
fun teleportLookRotation(
    fromX: Double, fromY: Double, fromZ: Double,
    toX: Double, toY: Double, toZ: Double,
): TeleportRotation {
    val dx = toX - fromX
    val dy = toY - fromY
    val dz = toZ - fromZ
    val horizontal = sqrt(dx * dx + dz * dz)
    val pitch = wrapTeleportDegrees((-(Math.toDegrees(atan2(dy, horizontal)))).toFloat())
    val yaw = wrapTeleportDegrees((Math.toDegrees(atan2(dz, dx)) - 90.0).toFloat())
    return TeleportRotation(yaw, pitch)
}

/**
 * The rotation a teleported entity ends up with, like vanilla's `teleportToPos`: a `facing` point
 * wins (looked at from the entity's feet at the destination), then an explicit [rotation] (already
 * resolved against the command source), otherwise the entity keeps its [own] rotation.
 * The pitch is clamped to [-90, 90] like vanilla does when it applies it.
 */
fun resolveTeleportRotation(
    own: TeleportRotation,
    rotation: TeleportRotation?,
    destinationX: Double, destinationY: Double, destinationZ: Double,
    facing: Triple<Double, Double, Double>?,
): TeleportRotation {
    val result = when {
        facing != null -> teleportLookRotation(
            destinationX, destinationY, destinationZ,
            facing.first, facing.second, facing.third,
        )

        rotation != null -> rotation
        else -> own
    }
    return TeleportRotation(wrapTeleportDegrees(result.yaw), result.pitch.coerceIn(-90.0f, 90.0f))
}
