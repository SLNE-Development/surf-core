package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.arguments.ArgumentSuggestions
import dev.jorel.commandapi.arguments.CustomArgument
import dev.jorel.commandapi.arguments.GreedyStringArgument
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.language
import org.bukkit.command.CommandSender

/** The keys of the suggested restart reasons, suggested as plain text in the sender's language. */
private val RESTART_REASON_KEYS = listOf(
    "essentials.restart.reason-suggestion.maintenance",
    "essentials.restart.reason-suggestion.update",
    "essentials.restart.reason-suggestion.problems",
    "essentials.restart.reason-suggestion.bugs",
)

class GreedyRestartReasonArgument(nodeName: String) :
    CustomArgument<String, String>(GreedyStringArgument(nodeName), { info ->
        info.input
    }) {
    init {
        this.replaceSuggestions(
            ArgumentSuggestions.stringCollection<CommandSender> { info ->
                val language = info.sender.language()
                RESTART_REASON_KEYS.map { SurfTranslations.translator.raw(it, language) }
            }
        )
    }
}
