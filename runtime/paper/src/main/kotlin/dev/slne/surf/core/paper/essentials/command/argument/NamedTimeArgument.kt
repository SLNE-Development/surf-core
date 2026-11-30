package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.CommandTree
import dev.jorel.commandapi.arguments.Argument
import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.NamespacedKeyArgument
import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.paper.essentials.util.time.NamedTime
import org.bukkit.NamespacedKey
import org.bukkit.command.CommandSender

/**
 * The `<timemarker>` of `/time set` (vanilla `minecraft:resource_location`): a time marker of the
 * overworld clock, `minecraft:` may be left out.
 */
class NamedTimeArgument(nodeName: String) :
    CustomArgument<NamedTime, NamespacedKey>(NamespacedKeyArgument(nodeName), { info ->
        NamedTime.byKey(info.currentInput().asString())
            ?: throw CustomArgumentException.fromAdventureComponent {
                buildText {
                    appendErrorPrefix()
                    error("Die Zeit wurde nicht gefunden.")
                }
            }
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection<CommandSender> {
                NamedTime.entries.filter { it.showInCommands }
                    .flatMap { listOf(it.key.substringAfter(':'), it.key) }
            }
        )
    }
}

inline fun Argument<*>.namedTimeArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): Argument<*> = then(
    NamedTimeArgument(nodeName).setOptional(optional).apply(block)
)

inline fun CommandTree.namedTimeArgument(
    nodeName: String,
    optional: Boolean = false,
    block: Argument<*>.() -> Unit = {}
): CommandTree = then(
    NamedTimeArgument(nodeName).setOptional(optional).apply(block)
)
