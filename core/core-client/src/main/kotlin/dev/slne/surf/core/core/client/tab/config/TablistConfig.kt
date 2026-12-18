package dev.slne.surf.core.core.client.tab.config

import dev.slne.surf.api.core.config.constraints.PositiveNumber
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

@ConfigSerializable
data class TablistConfig(
    @Comment(
        "A header for every language, as MiniMessage. Empty: the translated text tab.header " +
                "(/surfcore i18n set <language> tab.header <text>)."
    )
    val header: String = "",

    @Comment("Like header, for the footer. Empty: the translated text tab.footer.")
    val footer: String = "",

    @Comment(
        "How often, in seconds, the header and the footer are rendered again while they " +
                "contain placeholders the tablist cannot observe.\n" +
                "\n" +
                "The tablist knows when its own placeholders change and updates the moment they do." +
                "A placeholder some other plugin contributes comes without any such event, so " +
                "a header or footer containing one is looked at on this interval instead of being " +
                "left stale. It only applies to a template that actually contains one.\n" +
                "\n" +
                "Such a template also has to be rendered for every player separately, so lowering " +
                "this is what makes the tablist expensive on a busy server.\n" +
                "\n" +
                "The minimum is 1 second."
    )
    @PositiveNumber
    val unknownPlaceholderRefreshSeconds: Int = 5
)
