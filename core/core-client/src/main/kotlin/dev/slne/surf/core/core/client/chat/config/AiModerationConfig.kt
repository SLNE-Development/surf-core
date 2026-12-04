package dev.slne.surf.core.core.client.chat.config

import dev.slne.surf.core.api.chat.message.MessageType
import dev.slne.surf.api.core.config.constraints.NotBlank
import dev.slne.surf.api.core.config.constraints.PositiveNumber
import dev.slne.surf.api.core.config.constraints.Range
import dev.slne.surf.core.core.client.chat.ai.OpenAiLogLevel
import dev.slne.surf.core.core.client.config.ConfigStore
import dev.slne.surf.core.core.client.config.StoredConfig
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText
import org.spongepowered.configurate.objectmapping.ConfigSerializable
import org.spongepowered.configurate.objectmapping.meta.Comment

@ConfigSerializable
data class AiModerationConfig(
    @Comment("Whether AI-based chat moderation is enabled.")
    var enabled: Boolean = true,

    @Comment(
        "The message types the AI moderation classifies, e.g. GLOBAL, CLAN_CHAT, DIRECT. " +
                "Every classified message is sent to OpenAI as plain text and flagged messages are shown " +
                "to the team and the webhook, so private messages (DIRECT) are only classified when listed."
    )
    val messageTypes: List<String> = listOf("GLOBAL", "CLAN_CHAT"),

    @Comment("The webhook URL used to send AI moderation alerts. Empty: no webhook.")
    val webhookUrl: String = "",

    @Comment("The log level for the OpenAI client. Set to OFF to disable logging. Available values: OFF, ERROR, INFO, DEBUG (DEBUG logs the chat messages sent).")
    val logLevel: OpenAiLogLevel = OpenAiLogLevel.OFF,

    @Comment("The avatar URL used for messages sent to the moderation webhook.")
    val webhookAvatarUrl: String = "https://i.imgur.com/4vEeYfH.png",

    @Comment(
        "The base URL used to link to a moderated player's user panel. " +
                "The player identifier is appended to this URL."
    )
    val userPanelPrefix: String = "https://support.castcrafter.de/players/",

    @Comment("The OpenAI moderation model used to classify chat messages.")
    @NotBlank
    val model: String = "omni-moderation-latest",

    @Comment("Whether players should automatically be muted when a moderation threshold is exceeded.")
    val autoMuteEnabled: Boolean = false,

    @field:Comment("The duration of an automatic mute in days. Must be greater than zero.")
    @PositiveNumber
    val autoMuteDurationDays: Long = 7,

    @Comment(
        "The confidence thresholds for the individual moderation categories. " +
                "Values must be between 0.0 and 1.0. Lower values make moderation more sensitive."
    )
    val thresholds: AiModerationThresholds = AiModerationThresholds()
) {
    /** Whether messages are classified at all, see [isAiModerationActive]. */
    val isActive: Boolean get() = isAiModerationActive(enabled, openAiApiKey)

    /** Whether messages of [type] are classified (and so sent to OpenAI), see [messageTypes]. */
    fun moderates(type: MessageType): Boolean = messageTypes.any { it.equals(type.value, ignoreCase = true) }

    companion object {
        /** The environment variable holding the OpenAI API key (a secret, never in the store). */
        const val API_KEY_ENV = "SURF_CORE_CHAT_OPENAI_API_KEY"

        /** The former `user-panel-prefix` default, replaced by the current one when migrating. */
        private const val OLD_USER_PANEL_PREFIX = "https://support.castcrafter.de/core/core-players/"

        lateinit var stored: StoredConfig<AiModerationConfig>
            private set

        /**
         * Registers the AI moderation config in the config store as section `ai-moderation` of
         * feature `chat`. The former `ai-moderation.yml` in [dataPath] is migrated once; its
         * `api-key` is not (set [API_KEY_ENV] instead).
         */
        suspend fun init(dataPath: Path) {
            val legacyFile = dataPath.resolve("ai-moderation.yml")
            fixLegacyUserPanelPrefix(legacyFile)
            stored = ConfigStore.register(CHAT_CONFIG_FEATURE, section = "ai-moderation", legacyFile = legacyFile)
        }

        /** The former migration 1 of `ai-moderation.yml`, applied before the file is migrated. */
        private fun fixLegacyUserPanelPrefix(legacyFile: Path) {
            if (!legacyFile.exists()) return
            val text = legacyFile.readText()
            if (OLD_USER_PANEL_PREFIX in text) {
                legacyFile.writeText(text.replace(OLD_USER_PANEL_PREFIX, "https://support.castcrafter.de/players/"))
            }
        }

        fun getConfig() = stored.value
    }
}

/** The OpenAI API key from [AiModerationConfig.API_KEY_ENV], or `""` when it is not set. */
val openAiApiKey: String get() = System.getenv(AiModerationConfig.API_KEY_ENV)?.trim().orEmpty()

@ConfigSerializable
data class AiModerationThresholds(
    @Range(min = 0.0, max = 1.0)
    val harassment: Double = 0.40,

    @Range(min = 0.0, max = 1.0)
    val harassmentThreatening: Double = 0.40,

    @Range(min = 0.0, max = 1.0)
    val hate: Double = 0.40,

    @Range(min = 0.0, max = 1.0)
    val hateThreatening: Double = 0.50,

    @Range(min = 0.0, max = 1.0)
    val illicit: Double = 0.50,

    @Range(min = 0.0, max = 1.0)
    val illicitViolent: Double = 0.60,

    @Range(min = 0.0, max = 1.0)
    val selfHarm: Double = 0.50,

    @Range(min = 0.0, max = 1.0)
    val selfHarmInstructions: Double = 0.50,

    @Range(min = 0.0, max = 1.0)
    val selfHarmIntent: Double = 0.50,

    @Range(min = 0.0, max = 1.0)
    val sexual: Double = 0.50,

    @Range(min = 0.0, max = 1.0)
    val sexualMinors: Double = 0.40,

    @Range(min = 0.0, max = 1.0)
    val violenceGraphic: Double = 0.50
)

val aiModerationConfig get() = AiModerationConfig.getConfig()

/**
 * Whether the AI moderation classifies messages: it must be [enabled] and have an [apiKey]. Without
 * a key every request to OpenAI fails, so an enabled moderation without one (the default config)
 * stays inactive instead of failing for every message.
 */
fun isAiModerationActive(enabled: Boolean, apiKey: String): Boolean = enabled && apiKey.isNotBlank()
