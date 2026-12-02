package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.NamespacedKeyArgument
import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import io.papermc.paper.world.Timeline
import io.papermc.paper.world.WorldClock
import org.bukkit.Keyed
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.command.CommandSender

/*
 * Vanilla `minecraft:resource` arguments of the world clock and timeline registries (26.3 `/time`).
 */

private fun <T : Keyed> registry(key: RegistryKey<T>): Registry<T> =
    RegistryAccess.registryAccess().getRegistry(key)

private fun <T : Keyed> registryKeySuggestions(key: RegistryKey<T>) =
    ArgumentSuggestions.stringCollection<CommandSender> {
        registry(key).keyStream().toList().flatMap { listOf(it.key, it.asString()) }
    }

/** A `minecraft:world_clock` resource, e.g. `minecraft:overworld`. */
class WorldClockArgument(nodeName: String) :
    CustomArgument<WorldClock, NamespacedKey>(NamespacedKeyArgument(nodeName), { info ->
        registry(RegistryKey.WORLD_CLOCK).get(info.currentInput())
            ?: throw translatedArgumentError(info.sender, "essentials.argument.world-clock-not-found", "clock" to info.input())
    }) {
    init {
        replaceSuggestions(registryKeySuggestions(RegistryKey.WORLD_CLOCK))
    }
}

/** A `minecraft:timeline` resource, e.g. `minecraft:day`. */
class TimelineArgument(nodeName: String) :
    CustomArgument<Timeline, NamespacedKey>(NamespacedKeyArgument(nodeName), { info ->
        registry(RegistryKey.TIMELINE).get(info.currentInput())
            ?: throw translatedArgumentError(info.sender, "essentials.argument.timeline-not-found", "timeline" to info.input())
    }) {
    init {
        replaceSuggestions(registryKeySuggestions(RegistryKey.TIMELINE))
    }
}
