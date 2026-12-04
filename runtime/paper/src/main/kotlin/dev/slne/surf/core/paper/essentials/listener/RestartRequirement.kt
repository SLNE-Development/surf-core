package dev.slne.surf.core.paper.essentials.listener

import dev.slne.surf.api.core.messages.adventure.buildText
import dev.slne.surf.core.api.join.JoinAttempt
import dev.slne.surf.core.api.join.JoinRequirement
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.paper.essentials.command.minecraft.isRestartJoinBlocked
import net.kyori.adventure.text.Component

/**
 * The `restart` join gate: nobody joins during the last seconds of a `/restart` countdown
 * (`joinBlockSeconds` of the restart config, 30 by default) or while the server shuts down for it.
 */
object RestartRequirement : JoinRequirement {
    const val ID = "restart"

    override suspend fun check(attempt: JoinAttempt): Component? =
        if (isRestartJoinBlocked()) restarting(SurfTranslations.language(attempt.uuid)) else null

    /** The disconnect screen in [language]. */
    private fun restarting(language: String) = buildText {
        appendDisconnectMessage(SurfTranslations.translator.raw("essentials.restart.join-title", language), {
            append(SurfTranslations.translate(language, "essentials.restart.join-reason"))
        }, {
            append(SurfTranslations.translate(language, "essentials.restart.join-footer"))
        })
    }
}
