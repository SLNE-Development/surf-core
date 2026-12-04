package dev.slne.surf.core.paper.chat.util

import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.core.client.chat.message.format.appendName
import dev.slne.surf.core.core.client.util.luckPermsPrefix
import net.kyori.adventure.text.event.ClickEvent
import org.bukkit.entity.Player

fun SurfComponentBuilder.appendName(
    player: Player,
    showTeleportButton: Boolean,
    language: String,
    teleport: ClickEvent<*>? = null,
) = appendName(player.name, player.uniqueId, luckPermsPrefix(player.uniqueId), showTeleportButton, language, teleport)
