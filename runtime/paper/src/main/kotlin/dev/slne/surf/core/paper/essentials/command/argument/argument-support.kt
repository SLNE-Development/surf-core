package dev.slne.surf.core.paper.essentials.command.argument

import dev.jorel.commandapi.arguments.CustomArgument.CustomArgumentException
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.i18n.Languages
import org.bukkit.command.CommandSender

/**
 * The exception a [dev.jorel.commandapi.arguments.CustomArgument] parser throws to reject its
 * input with [key] (a complete message, prefix included), rendered in the language of [sender]
 * (German when there is none).
 */
fun translatedArgumentError(
    sender: CommandSender?,
    key: String,
    vararg placeholders: Pair<String, Any?>,
): CustomArgumentException = CustomArgumentException.fromAdventureComponent(
    sender?.translate(key, *placeholders) ?: SurfTranslations.translate(Languages.FALLBACK, key, *placeholders)
)
