package dev.slne.surf.core.minestom.essentials.util

/*
 * Minestom-only essentials logic. The platform-neutral parts live in core-client
 * (dev.slne.surf.core.core.client.essentials.logic).
 */

/**
 * Converts a speed of `/speed` (0..10, like Bukkit's walk/fly speed times 10) to the value Minestom
 * uses: the movement speed attribute and the flying speed are half of Bukkit's speeds.
 */
fun speedToMinestom(speed: Double): Float = ((speed / 10).coerceIn(0.0, 1.0) / 2).toFloat()
