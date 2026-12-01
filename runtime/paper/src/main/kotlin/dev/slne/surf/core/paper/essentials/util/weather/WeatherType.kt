package dev.slne.surf.core.paper.essentials.util.weather

import com.github.shynixn.mccoroutine.folia.globalRegionDispatcher
import com.github.shynixn.mccoroutine.folia.launch
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.paper.plugin
import kotlin.random.Random
import org.bukkit.World

/**
 * The weather of `weather clear|rain|thunder`. [defaultDurationTicks] is the range vanilla samples
 * from when no duration is given (`ServerLevel.RAIN_DELAY`, `RAIN_DURATION`, `THUNDER_DURATION`).
 */
enum class WeatherType(
    val literal: String,
    val defaultDurationTicks: IntRange,
) {
    CLEAR("clear", 12_000..180_000),
    RAIN("rain", 12_000..24_000),
    THUNDER("thunder", 3_600..15_600);

    /** The translation key of the display name (`essentials.weather.type.clear`). */
    val nameKey: String get() = "essentials.weather.type.$literal"

    /** The display name in [language] as plain text, so it takes the colour around it. */
    fun displayName(language: String): String = SurfTranslations.translator.raw(nameKey, language)

    /** A vanilla default duration, uniformly sampled from [defaultDurationTicks]. */
    fun sampleDefaultDuration(random: Random = Random.Default): Int =
        random.nextInt(defaultDurationTicks.first, defaultDurationTicks.last + 1)

    /**
     * Sets the weather like vanilla's `ServerLevel.setWeatherParameters`: clear weather gets the
     * clear time, rain and thunder get the rain and thunder time. The flags are set first because
     * Bukkit's setters reset the durations.
     */
    fun setWeather(world: World, durationInTicks: Int) {
        plugin.launch(plugin.globalRegionDispatcher) {
            world.setStorm(this@WeatherType != CLEAR)
            world.isThundering = this@WeatherType == THUNDER
            world.clearWeatherDuration = if (this@WeatherType == CLEAR) durationInTicks else 0
            world.weatherDuration = if (this@WeatherType == CLEAR) 0 else durationInTicks
            world.thunderDuration = if (this@WeatherType == CLEAR) 0 else durationInTicks
        }
    }

    companion object {
        fun fromLiteral(literal: String): WeatherType? = entries.firstOrNull { it.literal == literal }
    }
}


fun World.getWeatherType(): WeatherType =
    when {
        isThundering -> WeatherType.THUNDER
        hasStorm() -> WeatherType.RAIN
        else -> WeatherType.CLEAR
    }
