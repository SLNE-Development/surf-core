package dev.slne.surf.core.core.client.chat.util

import dev.slne.surf.api.core.messages.adventure.nameOrNull
import dev.slne.surf.core.core.client.chat.platform.ChatPlatform
import dev.slne.surf.core.core.client.i18n.SurfTranslations
import java.util.*
import net.kyori.adventure.audience.Audience

fun Audience.nameOrUnknown() = nameOrNull() ?: "#Unknown"

/** Sends [key] in the language of the player identified by this UUID, if they are on this server. */
fun UUID.sendTranslated(key: String, vararg placeholders: Pair<String, Any?>) {
    ChatPlatform.sendMessage(this, SurfTranslations.translate(this, key, *placeholders))
}

fun UUID.hasPermission(permission: String) = ChatPlatform.hasPermission(this, permission)
