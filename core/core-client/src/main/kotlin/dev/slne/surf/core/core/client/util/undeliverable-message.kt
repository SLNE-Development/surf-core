package dev.slne.surf.core.core.client.util

import dev.slne.surf.core.core.client.i18n.SurfTranslations
import dev.slne.surf.core.i18n.Languages
import net.kyori.adventure.text.Component

/**
 * The neutral error shown when a message a player sent did not reach its receiver, e.g. a direct
 * message to a player who ignores the sender, in [language] (`common.command.undeliverable`).
 *
 * Deliberately says nothing about the reason, so the sender cannot find out whether they are
 * ignored. (A friend request blocked by an ignore instead says that the target accepts no friend
 * requests, see `friendRequestsDisabledMessage`.)
 */
fun undeliverableMessage(language: String = Languages.FALLBACK): Component =
    SurfTranslations.translate(language, "common.command.undeliverable")
