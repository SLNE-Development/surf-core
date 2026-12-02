package dev.slne.surf.core.core.common.transaction.config

import org.spongepowered.configurate.objectmapping.ConfigSerializable

/**
 * The transaction config. Clients keep it in the config store as feature `transaction` (see
 * `TransactionClient` in core-client); `/surfcore transaction reload` reloads it.
 *
 * @property payMinimum the smallest amount `/pay` moves (formerly fixed at 1)
 * @property payMaximum the largest amount `/pay` moves (formerly fixed at 9,999,999)
 * @property notificationSound whether players hear a sound when they receive money
 */
@ConfigSerializable
data class TransactionConfig(
    val payMinimum: Double = 1.0,
    val payMaximum: Double = 9_999_999.0,
    val notificationSound: Boolean = true
)
