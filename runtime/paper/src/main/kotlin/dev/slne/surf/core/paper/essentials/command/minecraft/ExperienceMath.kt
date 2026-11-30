package dev.slne.surf.core.paper.essentials.command.minecraft

import kotlin.math.floor

/**
 * The level progress vanilla's `experience set … points` stores: points within the current level,
 * so they must be below the points needed for the next level. `null` when out of range (vanilla
 * then skips the player).
 */
internal fun experienceProgressForPoints(points: Int, pointsNeededForNextLevel: Int): Float? {
    if (points < 0 || pointsNeededForNextLevel <= 0 || points >= pointsNeededForNextLevel) return null
    return points.toFloat() / pointsNeededForNextLevel
}

/** The points within the current level, as vanilla's `experience query … points` reports them. */
internal fun experiencePointsInLevel(progress: Float, pointsNeededForNextLevel: Int): Int =
    floor(progress * pointsNeededForNextLevel).toInt()
