package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.GreedyStringArgument
import dev.slne.surf.api.core.messages.adventure.buildText
import io.papermc.paper.registry.RegistryAccess
import io.papermc.paper.registry.RegistryKey
import io.papermc.paper.registry.tag.TagKey
import org.bukkit.NamespacedKey
import org.bukkit.command.CommandSender
import org.bukkit.entity.EntityType

/**
 * What `#<key>` names: one entity type ([tag] false) or every type of an entity type tag.
 */
data class EntityTypeSelection(val key: NamespacedKey, val tag: Boolean, val types: Set<EntityType>) {
    /** The single entity type, `null` for a tag. */
    val single: EntityType? get() = if (tag) null else types.single()
}

private val entityTypes get() = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENTITY_TYPE)

/**
 * Resolves `#<key>` against the entity type registry: an entity type first, then an entity type tag
 * (`minecraft:` may be left out). `null` if neither exists.
 */
fun resolveEntityTypeSelection(input: String): EntityTypeSelection? {
    val key = NamespacedKey.fromString(input.removePrefix("#").lowercase()) ?: return null
    entityTypes.get(key)?.let { return EntityTypeSelection(key, tag = false, types = setOf(it)) }

    val tagKey = TagKey.create(RegistryKey.ENTITY_TYPE, key)
    if (!entityTypes.hasTag(tagKey)) return null
    return EntityTypeSelection(key, tag = true, types = entityTypes.getTagValues(tagKey).toSet())
}

/**
 * `#<entity type>` or `#<entity type tag>` from the registry, e.g. `#zombie` or `#minecraft:undead`.
 */
class HashTagEntityTypeArgument(nodeName: String) :
    CustomArgument<EntityTypeSelection, String>(GreedyStringArgument(nodeName), { info ->
        val input = info.input()
        if (!input.startsWith("#")) {
            throw CustomArgumentException.fromAdventureComponent {
                buildText {
                    appendErrorPrefix()
                    error("Der Entitytyp muss mit # beginnen.")
                }
            }
        }
        resolveEntityTypeSelection(input)
            ?: throw CustomArgumentException.fromAdventureComponent {
                buildText {
                    appendErrorPrefix()
                    error("Der Entitytyp wurde nicht gefunden.")
                }
            }
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection<CommandSender> {
                val types = entityTypes.keyStream()
                    .filter { it != EntityType.PLAYER.key }
                    .map { "#${it.key}" }
                    .toList()
                val typeNames = types.toSet()
                val tags = entityTypes.tags
                    .map { it.tagKey().key().asString() }
                    .map { if (it.startsWith("minecraft:")) "#${it.removePrefix("minecraft:")}" else "#$it" }
                    .filterNot { it in typeNames }
                types + tags
            }
        )
    }
}

inline fun Argument<*>.hashTagEntityTypeArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    HashTagEntityTypeArgument(nodeName).setOptional(optional).apply(block)
)

inline fun CommandTree.hashTagEntityTypeArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    HashTagEntityTypeArgument(nodeName).setOptional(optional).apply(block)
)
