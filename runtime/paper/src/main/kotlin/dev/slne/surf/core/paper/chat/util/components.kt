package dev.slne.surf.core.paper.chat.util

import dev.slne.surf.api.core.messages.builder.SurfComponentBuilder
import dev.slne.surf.core.core.client.chat.message.format.appendName
import dev.slne.surf.core.core.client.util.luckPermsPrefix
import org.bukkit.entity.Player

fun SurfComponentBuilder.appendName(player: Player, showTeleportButton: Boolean, language: String) =
    appendName(player.name, player.uniqueId, luckPermsPrefix(player.uniqueId), showTeleportButton, language)
