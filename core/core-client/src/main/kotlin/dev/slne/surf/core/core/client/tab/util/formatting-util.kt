package dev.slne.surf.core.core.client.tab.util

import dev.slne.surf.api.core.minimessage.miniMessage
import dev.slne.surf.core.core.client.tab.platform.TabViewer
import dev.slne.surf.core.core.client.tab.service.TablistRenderer
import dev.slne.surf.core.core.client.tab.service.TablistValues
import dev.slne.surf.core.core.client.util.OptionalDependencies
import io.github.miniplaceholders.api.MiniPlaceholders
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.Tag.selfClosingInserting
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver.resolver

/**
 * Everything MiniPlaceholders contributes; nothing on a server without MiniPlaceholders.
 */
private val miniPlaceholders: TagResolver by lazy {
    if (!OptionalDependencies.miniPlaceholders) return@lazy TagResolver.empty()
    resolver(
        MiniPlaceholders.globalPlaceholders(),
        MiniPlaceholders.audiencePlaceholders(),
        MiniPlaceholders.relationalPlaceholders(),
        MiniPlaceholders.relationalGlobalPlaceholders(),
        MiniPlaceholders.audienceGlobalPlaceholders()
    )
}

/**
 * Every known placeholder the update snapshotted, filled in as [values] read them, plus everything
 * MiniPlaceholders contributes.
 */
fun tablistPlaceholders(values: TablistValues): TagResolver {
    val resolvers = TagResolver.builder().resolver(miniPlaceholders)

    for (placeholder in values.placeholders) {
        val value = values.read(placeholder) ?: continue
        resolvers.tag(placeholder.tagName, selfClosingInserting(value))
    }

    return resolvers.build()
}

fun String.formatWithAdventure(
    player: TabViewer,
    placeholders: TagResolver
): Component = miniMessage.deserialize(this, player.audience, placeholders)

fun String.formatWithAdventure(
    placeholders: TagResolver
): Component = miniMessage.deserialize(this, placeholders)

/**
 * Renders templates with Adventure MiniMessage.
 */
object AdventureTablistRenderer : TablistRenderer {

    override fun placeholders(values: TablistValues) = tablistPlaceholders(values)

    override fun render(template: String, player: TabViewer?, placeholders: TagResolver) =
        if (player == null) {
            template.formatWithAdventure(placeholders)
        } else {
            template.formatWithAdventure(player, placeholders)
        }
}
