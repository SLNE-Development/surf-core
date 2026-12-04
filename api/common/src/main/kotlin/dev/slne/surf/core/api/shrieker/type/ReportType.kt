package dev.slne.surf.core.api.shrieker.type

import dev.slne.surf.api.core.messages.adventure.buildText
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.ComponentLike

/**
 * The category of a [dev.slne.surf.core.api.shrieker.Report]. The legacy table stores it by
 * ordinal: only ever append entries.
 */
@Deprecated("Shrieker has no implementation yet: nothing creates or reads reports. This type will change when it gets one.")
enum class ReportType(val displayName: String) : ComponentLike {
    CHAT("Chat"),
    TROLLING("Trolling"),
    SKIN("Skin"),
    NAME("Name"),
    BOOSTING("Boosting/IRL-Trading"),
    EXPLOITING("Bugusing"),
    CLAN_NAME("Clan Name"),
    VOICE("Voicechat"),;

    override fun asComponent() = buildText {
        red(displayName)
    }
}