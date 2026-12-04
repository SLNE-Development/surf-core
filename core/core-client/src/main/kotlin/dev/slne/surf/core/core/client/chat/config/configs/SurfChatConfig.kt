package dev.slne.surf.core.core.client.chat.config.configs

import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Setting

@ConfigSerializable
data class SurfChatConfig(
    val itemPlaceholder: Boolean = true,
    val connectionMessageConfig: ConnectionMessageConfig = ConnectionMessageConfig(),
    val spamConfig: SpamConfig = SpamConfig(),
    @Setting("autoDisabling")
    val autoDisablingConfig: AutoDisablingConfig = AutoDisablingConfig(),
    @Setting("joinMotd")
    val chatMotdConfig: ChatMotdConfig = ChatMotdConfig(),

    /**
     * The links players may post: a host (allowing its subdomains too), optionally followed by a
     * path prefix that only allows that path and the paths below it, see
     * [dev.slne.surf.core.core.client.chat.util.AllowedLink].
     */
    val allowedDomains: List<String> = mutableListOf(
        "castcrafter.de",
        "twitch.tv/castcrafter",
        "youtube.com/castcrafter",
        "discord.gg/castcrafter"
    )
)
