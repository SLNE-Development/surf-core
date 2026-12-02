package dev.slne.surf.core.velocity.maintenance.command.argument

import com.mojang.brigadier.exceptions.CommandSyntaxException
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType
import com.velocitypowered.api.command.VelocityBrigadierMessage
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.core.client.i18n.translate
import dev.slne.surf.core.i18n.Languages
import net.kyori.adventure.audience.Audience

/** An argument error with the text [key] in the language of the command [source]. */
internal fun argumentError(source: Any?, key: String): CommandSyntaxException {
    val message = (source as? Audience)?.translate(key) ?: SurfTranslations.translate(Languages.FALLBACK, key)
    return SimpleCommandExceptionType(VelocityBrigadierMessage.tooltip(message)).create()
}
