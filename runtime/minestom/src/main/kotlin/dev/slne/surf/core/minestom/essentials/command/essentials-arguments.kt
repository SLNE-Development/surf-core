package dev.slne.surf.core.minestom.essentials.command

import dev.slne.surf.api.minestom.command.argument.CustomArgument
import dev.slne.surf.api.minestom.command.argument.GreedyStringArgument
import dev.slne.surf.api.minestom.command.argument.ResourceLocationArgument
import dev.slne.surf.api.minestom.command.argument.StringArgument
import dev.slne.surf.api.minestom.command.suggestion.ArgumentSuggestions
import dev.slne.surf.core.minestom.command.failCommand
import dev.slne.surf.core.minestom.essentials.util.parseDuration
import dev.slne.surf.core.minestom.essentials.util.parseSignedTicks
import java.time.Duration
import net.minestom.server.entity.EntityType
import net.minestom.server.entity.attribute.Attribute
import net.minestom.server.item.Material

/** An item type for `/give` and `/clear` (vanilla's `item_stack`/`item_predicate` without components). */
class MaterialArgument(nodeName: String) : CustomArgument<Material, net.kyori.adventure.key.Key>(
    ResourceLocationArgument(nodeName), { info ->
        Material.fromKey(info.baseValue)?.takeUnless { it == Material.AIR }
            ?: failCommand("Das Item ${info.currentInput} wurde nicht gefunden.")
    }) {
    init {
        replaceSuggestions(ArgumentSuggestions.strings { info ->
            Material.values().filter { it != Material.AIR }.map { it.key().asString() }
                .filter { it.startsWith(info.currentArg) || it.removePrefix("minecraft:").startsWith(info.currentArg) }
        })
    }
}

/** An attribute of the attribute registry, e.g. `minecraft:max_health`. */
class AttributeArgument(nodeName: String) : CustomArgument<Attribute, net.kyori.adventure.key.Key>(
    ResourceLocationArgument(nodeName), { info ->
        Attribute.fromKey(info.baseValue) ?: failCommand("Das Attribut ${info.currentInput} wurde nicht gefunden.")
    }) {
    init {
        replaceSuggestions(ArgumentSuggestions.strings { info ->
            Attribute.values().map { it.key().asString() }
                .filter { it.startsWith(info.currentArg) || it.removePrefix("minecraft:").startsWith(info.currentArg) }
        })
    }
}

/** The named times of `/time set`, vanilla's time markers of the overworld clock. */
enum class NamedTime(val key: String, val timeName: String, val ticks: Long) {
    DAY("day", "Tag", 1_000),
    NOON("noon", "Mittag", 6_000),
    NIGHT("night", "Nacht", 13_000),
    MIDNIGHT("midnight", "Mitternacht", 18_000),
}

/** `/time set <timemarker>`: `day`, `noon`, `night` or `midnight` (optionally `minecraft:`). */
class NamedTimeArgument(nodeName: String) : CustomArgument<NamedTime, net.kyori.adventure.key.Key>(
    ResourceLocationArgument(nodeName), { info ->
        NamedTime.entries.firstOrNull { it.key == info.baseValue.value() && info.baseValue.namespace() == "minecraft" }
            ?: failCommand("Die Zeitmarke ${info.currentInput} wurde nicht gefunden.")
    }) {
    init {
        replaceSuggestions(ArgumentSuggestions.strings(NamedTime.entries.map { it.key }))
    }
}

/** Vanilla's time syntax with a sign (`-100`, `5s`, `1d`), in ticks, for `/time add`. */
class SignedTimeArgument(nodeName: String) : CustomArgument<Int, String>(StringArgument(nodeName), { info ->
    parseSignedTicks(info.currentInput) ?: failCommand("Bitte gebe eine gültige Zeit an.")
}) {
    init {
        replaceSuggestions(ArgumentSuggestions.strings("1000", "-1000", "1d", "30s", "100t"))
    }
}

/** An essentials duration (`10s`, `5m`, `2h`, `1d`, `1w`, `infinite`). */
class DurationArgument(nodeName: String) : CustomArgument<Duration, String>(StringArgument(nodeName), { info ->
    parseDuration(info.currentInput) ?: failCommand("Bitte gebe eine gültige Dauer an.")
}) {
    init {
        replaceSuggestions(
            ArgumentSuggestions.strings(
                "10s", "30s", "1m", "5m", "10m", "30m", "1h", "2h", "6h", "12h", "1d", "2d", "3d", "1w", "infinite"
            )
        )
    }
}

/** `/kill #<type>`: every entity of a type in the sender's reach (players excluded). */
class HashTagEntityTypeArgument(nodeName: String) :
    CustomArgument<EntityType, String>(GreedyStringArgument(nodeName), { info ->
        val input = info.currentInput.trim()
        if (!input.startsWith("#")) failCommand("Der Entitytyp wurde nicht gefunden.")
        runCatching { EntityType.fromKey(input.removePrefix("#").lowercase()) }.getOrNull()
            ?.takeUnless { it == EntityType.PLAYER }
            ?: failCommand("Der Entitytyp wurde nicht gefunden.")
    }) {
    init {
        replaceSuggestions(ArgumentSuggestions.strings { info ->
            EntityType.values().filter { it != EntityType.PLAYER }.map { "#${it.key().value()}" }
                .filter { it.startsWith(info.currentArg) }
        })
    }
}

/** The restart reason with the old suggestions. */
class RestartReasonArgument(nodeName: String) :
    CustomArgument<String, String>(GreedyStringArgument(nodeName), { info -> info.currentInput }) {
    init {
        replaceSuggestions(
            ArgumentSuggestions.strings(
                "Es werden Wartungsarbeiten durchgeführt.",
                "Der Server wird geupdatet.",
                "Es werden Probleme behoben.",
                "Es werden Fehler behoben."
            )
        )
    }
}
