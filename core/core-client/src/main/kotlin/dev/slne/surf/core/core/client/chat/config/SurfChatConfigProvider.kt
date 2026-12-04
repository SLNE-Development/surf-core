package dev.slne.surf.core.core.client.chat.config

import dev.slne.surf.core.core.client.chat.config.configs.SurfChatConfig
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import java.nio.file.Path

/** The chat feature's name in the config store. */
const val CHAT_CONFIG_FEATURE = "chat"

lateinit var chatConfigProvider: StoredConfig<SurfChatConfig>
    private set

/** Whether the chat feature registered its config ([initChatConfig]); it is off otherwise. */
val isChatConfigLoaded: Boolean get() = ::chatConfigProvider.isInitialized

/** The current chat config; read it each time, admins can edit it at runtime. */
val chatConfig: SurfChatConfig get() = chatConfigProvider.value

/**
 * Registers the chat config in the config store as section `config` of feature `chat`
 * (`/surfcore config set chat config.spam-config.amount 5`). The former `config.yml` in
 * [dataPath] is migrated once.
 */
suspend fun initChatConfig(dataPath: Path) {
    chatConfigProvider = ConfigStore.register(
        CHAT_CONFIG_FEATURE,
        section = "config",
        legacyFile = dataPath.resolve("config.yml")
    )
}
