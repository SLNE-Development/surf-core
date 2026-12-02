package dev.slne.surf.core.paper.vanish.util

import dev.slne.surf.api.core.messages.Colors
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor

/** The client's key bound to `key.<key>` (e.g. `sneak`), shown in [color]. */
fun keyComponent(key: String, color: TextColor = Colors.WHITE): Component =
    Component.keybind("key.$key").color(color)
