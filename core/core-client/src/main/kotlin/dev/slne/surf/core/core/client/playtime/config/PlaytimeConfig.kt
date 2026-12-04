package dev.slne.surf.core.core.client.playtime.config

import org.spongepowered.configurate.objectmapping.ConfigSerializable

@ConfigSerializable
data class PlaytimeConfig(
    val paycheck: PaycheckConfig = PaycheckConfig(),
    val eventCoinPayout: EventCoinPayoutConfig = EventCoinPayoutConfig(),
    val afk: AfkConfig = AfkConfig()
)

@ConfigSerializable
data class AfkConfig(
    /** Minutes without activity after which a player is afk (at least 1). */
    val minutes: Long = 3
)

@ConfigSerializable
data class PaycheckConfig(
    val enabled: Boolean = false,
    val intervalMinutes: Long = 60,
    val amount: Int = 500,
    val maxBalance: Int = 100000
)

@ConfigSerializable
data class EventCoinPayoutConfig(
    val enabled: Boolean = false,
    val currencyName: String = "halloweencoin",
    val intervalMinutes: Long = 60,
    val amount: Int = 100,
    val maxBalance: Int? = null
)
